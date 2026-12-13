# Урок 4. Парковка **virtual thread**: **continuation**, **heap** и **Poller**

После урока вы сможете по шагам объяснить, что происходит с **virtual thread**, когда он ждёт ответ базы данных по сети. Вы также сможете показать в исходниках JDK 27, кто будит этот поток и где он хранится, пока ждёт.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson04-teoriya)
  - [Задача и контекст](#lesson04-zadacha-i-kontekst)
  - [Неблокирующий сокет и регистрация в ОС](#lesson04-neblokiruyushchiy-soket)
  - [Парковка и continuation](#lesson04-parkovka-i-continuation)
  - [Где хранится спящий virtual thread](#lesson04-gde-khranitsya)
  - [Кто будит virtual thread](#lesson04-kto-budit)
  - [Возобновление работы и mount](#lesson04-vozobnovlenie-i-mount)
  - [Как посмотреть код в IntelliJ IDEA](#lesson04-intellij-idea)
  - [Пример: запрос к базе данных по сокету](#lesson04-primer)
- [Выводы](#lesson04-vyvody)
- [Ссылки](#lesson04-ssylki)
- [Задание](#lesson04-zadanie)
  - [Ситуация](#lesson04-zadanie-situatsiya)
  - [Что нужно написать](#lesson04-zadanie-chto-napisat)
  - [Как проверить](#lesson04-zadanie-kak-proverit)
  - [Подсказка](#lesson04-zadanie-podskazka)

<a id="lesson04-teoriya"></a>
## Теория

<a id="lesson04-zadacha-i-kontekst"></a>
### Задача и контекст

Урок 3 показал, что десять тысяч **blocking** задач на **virtual threads** работают дёшево. Этот урок объясняет, как это устроено внутри JDK 27.

Возьмём обычную задачу из сервиса. **virtual thread** отправляет SQL-запрос в базу данных по сетевому сокету. Потом он читает ответ из того же сокета. Ответ придёт через несколько сотен миллисекунд.

В уроке участвуют такие потоки и объекты.

- **virtual thread** выполняет код задачи. Это объект класса `java.lang.VirtualThread`.
- **carrier thread** это **platform thread**, на котором сейчас выполняется **virtual thread**.
- **scheduler** это `ForkJoinPool`, который хранит **carrier threads** и раздаёт им **virtual threads**.
- **Poller** это служебный объект JDK. Он следит за сокетами, которые ждут данные. Его цикл работает в отдельном потоке. Такой поток в уроке называется **Poller thread**.

Пока ответа нет, **virtual thread** не может продолжить работу. Если бы он держал **carrier thread**, этот **platform thread** простаивал бы вместе с ним. **carrier threads** мало, обычно по числу ядер процессора. Несколько ждущих запросов заняли бы их все. Поэтому **virtual thread** на время ожидания должен отпустить **carrier thread**.

Дальше разберём этот путь по шагам.

1. Сокет переводится в **non-blocking** режим и регистрируется в механизме событий ОС.
2. **virtual thread** паркуется. Его **stack frames** уходят в **heap**, и **carrier thread** освобождается.
3. Ответ приходит. **Poller thread** будит **virtual thread** через `unpark()`.
4. **scheduler** снова монтирует **virtual thread** на **carrier thread**, и код продолжает работу.

Итак, мы поставили задачу. **virtual thread** ждёт ответ базы данных и на это время не должен занимать **carrier thread**.

<a id="lesson04-neblokiruyushchiy-soket"></a>
### Неблокирующий сокет и регистрация в ОС

Сначала разберём, что такое **non-blocking** сокет. Обычное чтение из сокета ждёт внутри ОС, пока не придут байты. Чтение из **non-blocking** сокета не ждёт. Если байтов нет, ОС сразу возвращает ответ «данных пока нет».

Класс `java.net.Socket` сам не читает данные. Он передаёт работу классу `sun.nio.ch.NioSocketImpl`. Этот класс объявлен и реализован в файле `NioSocketImpl.java` пакета `sun.nio.ch` модуля `java.base`. Его создаёт метод `SocketImpl.createPlatformSocketImpl` строкой `new NioSocketImpl(server)`.

Когда **virtual thread** вызывает `read()` у `InputStream` сокета, вызов доходит до закрытого метода `NioSocketImpl.implRead`. Перед чтением этот метод вызывает `configureNonBlockingIfNeeded`. Javadoc метода говорит: «Ensures that the socket is configured non-blocking invoked on a virtual thread or the operation has a timeout».

- Перевод: «Гарантирует, что сокет настроен как **non-blocking**, если метод вызван в **virtual thread** или у операции есть **timeout**».

Затем `implRead` пробует прочитать байты методом `tryRead`. Если байтов нет, он вызывает `park` и потом пробует снова:

```java
n = tryRead(fd, b, off, len);
while (IOStatus.okayToRetry(n) && isOpen()) {
    park(fd, Net.POLLIN);
    n = tryRead(fd, b, off, len);
}
```

- `Net.POLLIN` означает событие «в сокете появились данные для чтения».
- Цикл повторяет чтение, пока байты не придут или сокет не закроют.

Метод `park` класса `NioSocketImpl` проверяет вид текущего потока:

```java
Thread t = Thread.currentThread();
if (t.isVirtual()) {
    Poller.poll(fdVal(fd), event, nanos, this::isOpen);
```

- Для **virtual thread** ожидание передаётся в `sun.nio.ch.Poller`.
- Для **platform thread** вызывается `Net.poll`, и **OS thread** ждёт внутри ОС.

Класс `sun.nio.ch.Poller` объявлен в файле `Poller.java` пакета `sun.nio.ch`. Это абстрактный класс. Javadoc класса говорит: «I/O poller to allow virtual threads park until a file descriptor is ready for I/O».

- Перевод: «**Poller** ввода и вывода, который позволяет **virtual threads** парковаться, пока **file descriptor** не станет готов к вводу и выводу».

**file descriptor** это номер, под которым ОС знает открытый сокет. В коде JDK он называется `fdVal`.

Статический метод `Poller.poll(int fdVal, int event, long nanos, BooleanSupplier isOpen)` описан так: «Parks the current thread until a file descriptor is ready for the given op».

- Перевод: «Паркует текущий поток, пока **file descriptor** не станет готов к заданной операции».

Внутри этот метод выбирает **Poller** по номеру сокета и вызывает закрытый метод `startPoll`. Метод `startPoll` делает две вещи.

- Он кладёт текущий **virtual thread** в таблицу **Poller** под номером сокета: `map.put(fdVal, Thread.currentThread())`.
- Он регистрирует сокет в механизме событий ОС методом `implStartPoll(fdVal)`.

Javadoc метода `implStartPoll` говорит: «Register the file descriptor with the I/O event management facility so that it is polled when the file descriptor is ready for I/O. The registration is "one shot", meaning it should be polled at most once».

- Перевод: «Регистрирует **file descriptor** в механизме событий ввода и вывода ОС, чтобы его опросили, когда он станет готов. Регистрация одноразовая, то есть сработает не больше одного раза».

Метод `implStartPoll` абстрактный. Его реализует свой класс для каждой ОС. В JDK 27 это такие классы.

- Linux: класс `EPollPoller` на механизме **epoll**. Регистрация идёт через `EPoll.ctl` с флагом `EPOLLONESHOT`.
- macOS: класс `KQueuePoller` на механизме **kqueue**. Регистрация идёт через `KQueue.register` с флагом `EV_ONESHOT`.
- Windows: класс `WEPollPoller` на библиотеке **wepoll**. Это реализация интерфейса **epoll** для Windows. Регистрация идёт через `WEPoll.ctl` с флагом `EPOLLONESHOT`.

Класс для своей ОС выбирает `sun.nio.ch.DefaultPollerProvider`. У каждой ОС свой файл с этим классом.

Итак, мы перевели сокет в **non-blocking** режим через `NioSocketImpl.configureNonBlockingIfNeeded`. Метод `Poller.poll` записал **virtual thread** в таблицу **Poller** и зарегистрировал сокет в **epoll**, **kqueue** или **wepoll**.

<a id="lesson04-parkovka-i-continuation"></a>
### Парковка и **continuation**

После регистрации сокета **Poller** вызывает `LockSupport.park()`. Класс `java.util.concurrent.locks.LockSupport` объявлен в файле `LockSupport.java`. Для **virtual thread** метод `park()` уходит в `VirtualThread.park()`:

```java
public static void park() {
    if (Thread.currentThread().isVirtual()) {
        JLA.parkVirtualThread();
    } else {
        U.park(false, 0L);
    }
}
```

- `JLA.parkVirtualThread()` реализован в классе `java.lang.System`. Он вызывает `park()` у текущего **virtual thread**.
- Для **platform thread** вызывается `U.park`, и **OS thread** засыпает в ОС.

Метод `park()` объявлен в классе `java.lang.VirtualThread`. Javadoc метода говорит: «Parks until unparked or interrupted. If already unparked then the parking permit is consumed and this method completes immediately (meaning it doesn't yield)».

- Перевод: «Паркует поток, пока его не разбудят через **unpark** или не прервут. Если поток уже разбудили, то разрешение на парковку расходуется, и метод сразу завершается. Это значит, что **yield** не происходит».

Внутри `park()` ставит состояние `PARKING` и вызывает `yieldContinuation()`:

```java
setState(PARKING);
try {
    yielded = yieldContinuation();
```

Теперь нужно понятие **continuation**. **continuation** это объект, который хранит код задачи вместе с его **stack frames**. Его можно остановить посередине и позже продолжить с того же места. **stack frame** это запись о вызове одного метода: его локальные переменные и место, куда вернуться.

Класс `jdk.internal.vm.Continuation` объявлен в файле `Continuation.java` пакета `jdk.internal.vm`. Javadoc класса говорит: «A one-shot delimited continuation».

- Перевод: «Одноразовая ограниченная **continuation**».
- Ограниченная значит, что останавливается только часть стека от начала задачи до места остановки.

Каждый **virtual thread** хранит свою **continuation** в поле `private final Continuation cont`.

Метод `yieldContinuation()` класса `VirtualThread` вызывает `Continuation.yield(VTHREAD_SCOPE)`. Javadoc метода `yieldContinuation()` говорит: «Invokes Continuation.yield, notifying JVMTI (if enabled) to hide frames until the continuation continues».

- Перевод: «Вызывает `Continuation.yield` и сообщает JVMTI, если он включён, что **frames** нужно скрыть, пока **continuation** не продолжится».

Статический метод `Continuation.yield(ContinuationScope scope)` описан так: «Suspends the current continuations up to the given scope».

- Перевод: «Приостанавливает текущие **continuations** до заданной области».

Внутри `yield` вызывает native метод `doYield()`. В этот момент JVM копирует **stack frames** задачи со стека **carrier thread** в объект `jdk.internal.vm.StackChunk`. Этот объект лежит в **heap**. В классе `StackChunk` есть комментарий: «The stack itself is appended here by the VM, as well as some injected fields».

- Перевод: «Сам стек JVM дописывает сюда, вместе с несколькими служебными полями».
- `Continuation` хранит ссылку на последний такой объект в поле `private StackChunk tail`.

После `doYield()` стек **carrier thread** снова свободен. Управление возвращается в метод `runContinuation()` класса `VirtualThread`. Этот метод работает на **carrier thread** и когда-то запустил задачу строкой `cont.run()`. Javadoc метода говорит: «Runs or continues execution on the current thread. The virtual thread is mounted on the current thread before the task runs or continues. It unmounts when the task completes or yields».

- Перевод: «Запускает или продолжает выполнение в текущем потоке. **virtual thread** монтируется на текущий поток до того, как задача запустится или продолжится. Он выполняет **unmount**, когда задача завершается или выполняет **yield**».

В блоке `finally` метод `runContinuation()` вызывает `unmount()` и затем `afterYield()`. Метод `unmount()` убирает связь с **carrier thread** строкой `setCarrierThread(null)`. После этого `Thread.currentThread()` на **carrier thread** снова возвращает сам **carrier thread**.

Javadoc метода `afterYield()` говорит: «Invoked in the context of the carrier thread after the Continuation yields when parking, blocking on monitor enter, Object.wait, or Thread.yield».

- Перевод: «Вызывается на **carrier thread** после того, как **continuation** выполнила **yield** при парковке, при ожидании монитора, в `Object.wait` или в `Thread.yield`».
- Для парковки `afterYield()` ставит состояние `PARKED`.

Метод `runContinuation()` завершается. **carrier thread** возвращается в **scheduler** и берёт из очереди следующий **virtual thread**.

![Парковка virtual thread и перенос стека в heap](images/lesson04-parking-heap.png)

*Рисунок 1. **virtual thread** вызывает `park()`, `Continuation.yield` переносит его **stack frames** в `StackChunk` в **heap**, и **carrier thread** возвращается в **scheduler**.*

Итак, мы запарковали **virtual thread**. `VirtualThread.park()` вызвал `Continuation.yield`, JVM перенесла **stack frames** в **heap**, а `unmount()` освободил **carrier thread** для **scheduler**.

<a id="lesson04-gde-khranitsya"></a>
### Где хранится спящий **virtual thread**

Пока ответа нет, **virtual thread** не связан ни с одним потоком ОС. Он лежит в **heap** в виде трёх связанных объектов.

- Объект `VirtualThread` хранит состояние `PARKED` и ссылку на свою **continuation**.
- Объект `Continuation` хранит ссылку на `StackChunk`.
- Объект `StackChunk` хранит скопированные **stack frames** задачи.

Остаётся вопрос, как найти этот **virtual thread**, когда придут данные. Для этого у каждого **Poller** есть таблица:

```java
// maps file descriptors to parked Thread
private final Map<Integer, Thread> map = new ConcurrentHashMap<>();
```

- Перевод комментария: «Сопоставляет **file descriptors** запаркованным потокам».
- Ключ таблицы это номер сокета, а значение это ждущий **virtual thread**.

Метод `getState()` для состояния `PARKED` возвращает `Thread.State.WAITING`. Метод `toString()` в этот момент не показывает **carrier thread**, потому что связи с ним нет. Это видно в примере в конце урока.

Итак, мы выяснили, что спящий **virtual thread** лежит в **heap** как объекты `VirtualThread`, `Continuation` и `StackChunk`. Найти его можно по номеру сокета в таблице `map` у **Poller**.

<a id="lesson04-kto-budit"></a>
### Кто будит **virtual thread**

Будит **virtual thread** **Poller thread**. Какой это поток, зависит от режима **Poller**. Режим задаёт `enum Poller.Mode`, а выбирает его `DefaultPollerProvider` своей ОС.

На Linux в JDK 27 по умолчанию работает режим `VTHREAD_POLLERS`. Javadoc класса `VThreadsPollerGroup` говорит: «VTHREAD_POLLERS poller group. The read and write pollers are virtual threads. When read and write pollers need to block then they register with a system-wide "master poller" that runs in a dedicated platform thread».

- Перевод: «Группа **Poller** для режима `VTHREAD_POLLERS`. **Poller** для чтения и записи это **virtual threads**. Когда им нужно ждать, они регистрируются в общем главном **Poller**, который работает в отдельном **platform thread**».
- Главный **Poller** работает в **platform thread** с именем `Master-Poller`.
- **Poller** для чтения работают в **virtual threads** с именами `SubPoller-0`, `SubPoller-1` и так далее.

На macOS и Windows в JDK 27 по умолчанию работает режим `SYSTEM_THREADS`. Javadoc класса `SystemThreadsPollerGroup` говорит: «SYSTEM_THREADS poller group. The read and write pollers are system-wide platform threads».

- Перевод: «Группа **Poller** для режима `SYSTEM_THREADS`. **Poller** для чтения и записи это общие **platform threads**».
- Такой **platform thread** называется `Read-Poller`. Он сам ждёт в **kqueue** или **wepoll**.

Разберём путь на Linux.

1. `Master-Poller` ждёт в `EPoll.wait`. Его **OS thread** спит внутри ОС, а не крутит цикл.
2. База данных присылает байты. ОС отмечает событие на сокете в **epoll** того **SubPoller**, где сокет зарегистрирован.
3. `Master-Poller` просыпается и будит нужный **SubPoller**.
4. **SubPoller** выполняется на одном из **carrier threads**. Он вызывает свой метод `poll(0)`, читает события из **epoll** и для каждого сокета вызывает `polled(fd)`.

Метод `polled` объявлен в классе `Poller`. Javadoc метода говорит: «Callback by the poll method when a file descriptor is polled».

- Перевод: «Обратный вызов из метода `poll`, когда для **file descriptor** пришло событие».

```java
final void polled(int fdVal) {
    Thread t = map.remove(fdVal);
    if (t != null) {
        LockSupport.unpark(t);
    }
}
```

- `map.remove(fdVal)` достаёт ждущий **virtual thread** по номеру сокета.
- `LockSupport.unpark(t)` будит этот **virtual thread**.

Javadoc метода `LockSupport.unpark(Thread thread)` говорит: «Makes available the permit for the given thread, if it was not already available. If the thread was blocked on park then it will unblock».

- Перевод: «Выдаёт разрешение заданному потоку, если его ещё не было. Если поток был заблокирован в `park`, он разблокируется».

Для **virtual thread** `LockSupport.unpark` вызывает `VirtualThread.unpark()`. Javadoc этого метода говорит: «Re-enables this virtual thread for scheduling. If this virtual thread is parked then its task is scheduled to continue, otherwise its next call to park or parkNanos is guaranteed not to block».

- Перевод: «Снова делает этот **virtual thread** доступным для планирования. Если **virtual thread** запаркован, его задача ставится в план на продолжение. Иначе его следующий вызов `park` или `parkNanos` гарантированно не заблокируется».

Теперь главное. «Разбудить» не значит сразу выполнить код. `unpark()` делает две вещи:

```java
if ((s == PARKED || s == TIMED_PARKED) && compareAndSetState(s, UNPARKED)) {
    if (lazySubmit) {
        lazySubmitRunContinuation();
    } else {
        submitRunContinuation();
    }
```

- Он меняет состояние с `PARKED` на `UNPARKED`. Комментарий в `VirtualThread.java` говорит: «PARKED -> UNPARKED // unparked, may be scheduled to continue». Перевод: «разбужен, может быть поставлен в план на продолжение».
- Для состояния `UNPARKED` метод `getState()` возвращает `Thread.State.RUNNABLE`. Комментарий в коде: «runnable, not mounted». Перевод: «готов к работе, но не смонтирован».
- Он вызывает `submitRunContinuation()`. Этот метод кладёт задачу `runContinuation` в очередь **scheduler**.

Javadoc метода `submitRunContinuation()` говорит: «Submits the runContinuation task to the scheduler. For the default scheduler, and calling it on a worker thread, the task will be pushed to the local queue, otherwise it will be pushed to an external submission queue».

- Перевод: «Передаёт задачу `runContinuation` в **scheduler**. Если **scheduler** стандартный и метод вызван на его рабочем потоке, задача попадёт в локальную очередь этого потока. Иначе она попадёт во внешнюю очередь отправки».

На Linux `unpark` вызывает **SubPoller**, а он сам работает на **carrier thread**. Поэтому задача обычно попадает в локальную очередь этого **carrier thread**. Свободный **carrier thread** может забрать её оттуда.

![Ожидание сокета в ОС и пробуждение virtual thread через Poller](images/lesson04-poller-unpark.png)

*Рисунок 2. Сокет ждёт в **epoll**. `Master-Poller` будит **Poller thread** `SubPoller`, а тот находит **virtual thread** по номеру сокета и вызывает `unpark()`. **virtual thread** попадает в очередь **scheduler**.*

Итак, мы разобрали пробуждение. **Poller thread** получил событие от ОС, нашёл **virtual thread** в таблице `map` и вызвал `unpark()`. `unpark()` не запустил код, а перевёл поток в `UNPARKED` и поставил его в очередь **scheduler**.

<a id="lesson04-vozobnovlenie-i-mount"></a>
### Возобновление работы и **mount**

Задача `runContinuation` лежит в очереди **scheduler**. Свободный **carrier thread** берёт её и выполняет метод `runContinuation()`. Это может быть тот же **carrier thread**, что и до парковки, или другой.

Метод `runContinuation()` выполняет три шага.

1. Меняет состояние `UNPARKED` на `RUNNING`. Комментарий в коде: «UNPARKED -> RUNNING // continue execution after park». Перевод: «продолжить выполнение после парковки».
2. Вызывает `mount()`. Метод записывает **carrier thread** в поле `carrierThread` и строкой `carrier.setCurrentThread(this)` делает так, что `Thread.currentThread()` снова возвращает **virtual thread**.
3. Вызывает `cont.run()`.

Метод `Continuation.run()` описан так: «Mounts and runs the continuation body. If suspended, continues it from the last suspend point».

- Перевод: «Монтирует и выполняет тело **continuation**. Если она была приостановлена, продолжает её с последней точки остановки».

Внутри `run()` вызывает native метод `enterSpecial`. JVM возвращает **stack frames** из `StackChunk` в **heap** на стек **carrier thread**. Для **virtual thread** это выглядит так, будто вызов `Continuation.yield` просто вернул `true`.

Дальше стек раскручивается обратно.

- `VirtualThread.park()` завершается.
- `Poller.poll` в блоке `finally` вызывает `stopPoll` и снимает регистрацию сокета.
- Цикл в `NioSocketImpl.implRead` снова вызывает `tryRead`. Теперь байты есть, и метод их читает.
- `read()` возвращает ответ базы данных в код задачи.

![Монтирование virtual thread на свободный carrier thread и восстановление стека](images/lesson04-remount-resume.png)

*Рисунок 3. Свободный **carrier thread** берёт задачу из очереди **scheduler**, `mount()` связывает его с **virtual thread**, и `Continuation.run()` возвращает **stack frames** из **heap**. Код продолжает работу со следующей строки после `read()`.*

Итак, мы вернули **virtual thread** в работу. **scheduler** выдал свободный **carrier thread**, `mount()` связал его с **virtual thread**, а `Continuation.run()` вернул **stack frames** из **heap**.

<a id="lesson04-intellij-idea"></a>
### Как посмотреть код в IntelliJ IDEA

Все классы урока лежат в исходниках JDK. IntelliJ IDEA показывает их, если в проекте подключён JDK 27 с исходниками.

- Нажми `Ctrl+N`, включи поиск по классам JDK и введи `NioSocketImpl`. Нажми `Ctrl+F12` и выбери метод `implRead`.
- Поставь курсор на `Poller.poll` в методе `park` и нажми `Ctrl+B`. IDEA откроет класс `sun.nio.ch.Poller`.
- Поставь курсор на `implStartPoll` и нажми `Ctrl+Alt+B`. IDEA покажет реализацию для ОС вашего JDK. Для JDK под Windows это `WEPollPoller`.
- Поставь курсор на `park` в выражении `LockSupport.park()` и нажми `Ctrl+B`. Затем открой класс `VirtualThread` через `Ctrl+N` и найди методы `park`, `yieldContinuation`, `unpark`, `submitRunContinuation` и `runContinuation`.
- Нажми `Ctrl+N` и введи `Continuation` из пакета `jdk.internal.vm`. Там лежат методы `yield` и `run`.

Исходники JDK для Windows содержат классы только для Windows. Поэтому класс `EPollPoller` в такой IDEA не найдётся. Класс `DefaultPollerProvider` для Windows включает только режим `SYSTEM_THREADS`.

Итак, мы нашли весь путь парковки в IntelliJ IDEA через `Ctrl+N`, `Ctrl+B` и `Ctrl+Alt+B`.

<a id="lesson04-primer"></a>
### Пример: запрос к базе данных по сокету

Пример показывает парковку на живом сокете. Локальный `ServerSocket` изображает базу данных. **main thread** принимает подключение и отвечает только через триста миллисекунд. **virtual thread** с именем `query` отправляет запрос и ждёт ответ в `readLine()`.

Пока `query` ждёт, **main thread** смотрит на него снаружи. Он печатает `toString()`, состояние и **stack frames**, которые сейчас лежат в **heap**.

```java
public static void main(String[] args) throws Exception {
    // ServerSocket изображает базу данных, свободный порт выбирает ОС
    try (ServerSocket database = new ServerSocket(0)) {

        // virtual thread query отправляет запрос и ждёт ответ из сокета
        Thread query = Thread.ofVirtual().name("query").start(() -> {
            try (Socket socket = new Socket("localhost", database.getLocalPort())) {
                socket.getOutputStream().write("SELECT name FROM users WHERE id = 42\n".getBytes());
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));

                System.out.println("query до ожидания:    " + Thread.currentThread());

                // readLine ждёт байты от базы данных, здесь virtual thread паркуется
                String row = reader.readLine();

                System.out.println("query после ожидания: " + Thread.currentThread());
                System.out.println("ответ базы данных: " + row);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });

        // main thread принимает подключение и пока не отвечает
        try (Socket connection = database.accept()) {
            Thread.sleep(Duration.ofMillis(100));

            // смотрим на query снаружи, пока он ждёт данные
            System.out.println("query снаружи:        " + query + ", getState() = " + query.getState());

            // stack frames запаркованного query, только кадры механизма парковки
            List<String> frames = Arrays.stream(query.getStackTrace())
                    .map(frame -> frame.getClassName() + "." + frame.getMethodName())
                    .filter(name -> name.contains("VirtualThread") || name.contains("Poller") || name.contains("NioSocketImpl") || name.contains("LockSupport"))
                    .toList();
            frames.forEach(name -> System.out.println("    at " + name));

            // через 300 мс после подключения база данных отвечает
            Thread.sleep(Duration.ofMillis(200));
            connection.getOutputStream().write("id=42, name=Ivan\n".getBytes());

            // ждём, пока query прочитает ответ
            query.join();
        }
    }
}
```

Вывод на JDK 27 под Linux:

```text
query до ожидания:    VirtualThread[#33,query]/runnable@ForkJoinPool-1-worker-3
query снаружи:        VirtualThread[#33,query]/waiting, getState() = WAITING
    at java.lang.VirtualThread.park
    at java.lang.System$1.parkVirtualThread
    at java.util.concurrent.locks.LockSupport.park
    at sun.nio.ch.Poller.poll
    at sun.nio.ch.Poller$VThreadsPollerGroup.poll
    at sun.nio.ch.Poller.poll
    at sun.nio.ch.NioSocketImpl.park
    at sun.nio.ch.NioSocketImpl.park
    at sun.nio.ch.NioSocketImpl.implRead
    at sun.nio.ch.NioSocketImpl.read
    at sun.nio.ch.NioSocketImpl$1.read
    at java.lang.VirtualThread.run
query после ожидания: VirtualThread[#33,query]/runnable@ForkJoinPool-1-worker-3
ответ базы данных: id=42, name=Ivan
```

Номера потоков зависят от машины. Разберём вывод.

- До ожидания `toString()` показывает `@ForkJoinPool-1-worker-3`. Это **carrier thread**, на котором выполняется `query`.
- Во время ожидания в строке нет `@ForkJoinPool`. **virtual thread** выполнил **unmount** и не связан ни с одним **carrier thread**.
- `getState()` возвращает `WAITING`. Так `VirtualThread.getState()` показывает внутреннее состояние `PARKED`.
- **stack frames** читаются снаружи, хотя `query` не выполняется. Они лежат в `StackChunk` в **heap**. Цепочка идёт снизу вверх: `NioSocketImpl.read`, `implRead`, `park`, `Poller.poll`, `LockSupport.park`, `VirtualThread.park`.
- Метода `yieldContinuation` в списке нет. Он помечен аннотацией `@Hidden`, и JVM скрывает его из **stack trace**.
- Строка `Poller$VThreadsPollerGroup.poll` показывает режим `VTHREAD_POLLERS` на Linux. На Windows здесь будет `Poller$SystemThreadsPollerGroup.poll`.
- После ожидания `query` снова работает на **carrier thread**. В этом запуске он попал на тот же `worker-3`, потому что этот **carrier thread** был свободен. **scheduler** не обещает прежний **carrier thread**, и в другом запуске номер может быть другим.

Итак, мы увидели парковку на живом сокете. Во время ожидания у **virtual thread** нет **carrier thread**, его состояние `WAITING`, а **stack frames** лежат в **heap** и показывают путь через `NioSocketImpl` и `Poller` до `VirtualThread.park()`.

[↑ К оглавлению](#toc)

<a id="lesson04-vyvody"></a>
## Выводы

- Для **virtual thread** сокет работает в **non-blocking** режиме. Это включает `NioSocketImpl.configureNonBlockingIfNeeded`.
- Если данных нет, `NioSocketImpl.park` вызывает `Poller.poll`. **Poller** записывает поток в таблицу `map` по номеру сокета и регистрирует сокет в **epoll**, **kqueue** или **wepoll**.
- `VirtualThread.park()` вызывает `Continuation.yield`. JVM переносит **stack frames** в `StackChunk` в **heap**, а `unmount()` освобождает **carrier thread**.
- Спящий **virtual thread** это объекты в **heap**. Поток ОС за ним не закреплён.
- Будит его **Poller thread**. На Linux это **virtual thread** `SubPoller`, а ждёт в ОС **platform thread** `Master-Poller`. На macOS и Windows это **platform thread** `Read-Poller`.
- `unpark()` не запускает код. Он ставит состояние `UNPARKED` и кладёт **virtual thread** в очередь **scheduler** через `submitRunContinuation()`.
- Свободный **carrier thread** выполняет `runContinuation()`. `mount()` связывает его с **virtual thread**, `Continuation.run()` возвращает **stack frames**, и код продолжает работу после `read()`.

[↑ К оглавлению](#toc)

<a id="lesson04-ssylki"></a>
## Ссылки

- [JEP 444, Virtual Threads](https://openjdk.org/jeps/444)
- [Руководство Oracle по virtual threads](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)
- [Javadoc класса LockSupport](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/util/concurrent/locks/LockSupport.html)
- Исходники JDK 27 в файле `lib/src.zip`: `java.base/java/lang/VirtualThread.java`, `java.base/jdk/internal/vm/Continuation.java`, `java.base/jdk/internal/vm/StackChunk.java`, `java.base/sun/nio/ch/Poller.java`, `java.base/sun/nio/ch/NioSocketImpl.java`, `java.base/java/util/concurrent/locks/LockSupport.java`.
- [Исходники JDK 27 в репозитории openjdk/jdk27u](https://github.com/openjdk/jdk27u/tree/master/src/java.base): `share/classes/sun/nio/ch/Poller.java`, `linux/classes/sun/nio/ch/EPollPoller.java`, `macosx/classes/sun/nio/ch/KQueuePoller.java`, `windows/classes/sun/nio/ch/WEPollPoller.java`.

[↑ К оглавлению](#toc)

<a id="lesson04-zadanie"></a>
## Задание

<a id="lesson04-zadanie-situatsiya"></a>
### Ситуация

Урок 4 показал, что **virtual thread**, который ждёт ответ из сокета, выполняет **unmount** и лежит в **heap**. В задании вы проверите это сами на нескольких запросах сразу.

Сервис собирает отчёт о пользователе. Он одновременно запрашивает три источника: `users`, `orders` и `payments`. Каждый источник изображает локальный `ServerSocket`, который отвечает через триста миллисекунд.

<a id="lesson04-zadanie-chto-napisat"></a>
### Что нужно написать

Напишите метод `public static void main(String[] args) throws Exception` в стиле примера из раздела «Пример: запрос к базе данных по сокету».

- Создайте один `ServerSocket`. **main thread** принимает три подключения и отвечает в каждое строку с именем источника через триста миллисекунд.
- Запустите три **virtual threads** через `Executors.newVirtualThreadPerTaskExecutor()` в блоке `try` с ресурсами. Каждый **virtual thread** отправляет имя источника и читает ответ через `readLine()`.
- Каждая задача возвращает ответ через `Future<String>`.
- Пока задачи ждут ответ, напечатайте снаружи состояние каждого **virtual thread** через `getState()`. Для этого задача должна до ожидания сохранить `Thread.currentThread()` в потокобезопасную коллекцию.
- В конце напечатайте все три ответа и общее время в миллисекундах.

<a id="lesson04-zadanie-kak-proverit"></a>
### Как проверить

Запустите `main` и посмотрите на вывод.

- Во время ожидания все три **virtual threads** имеют состояние `WAITING`.
- В `toString()` ждущих потоков нет `@ForkJoinPool`.
- Все три ответа пришли.
- Общее время около трёхсот миллисекунд, а не девятисот. Значит, три запроса ждали одновременно.

<a id="lesson04-zadanie-podskazka"></a>
### Подсказка

Состояние ждущего потока показывает раздел «Где хранится спящий **virtual thread**». Запуск задач через **executor** и закрытие **executor** показаны в уроке 2.

- Для сохранения потоков подойдёт `ConcurrentHashMap.newKeySet()`.
- Подключения принимайте методом `accept()` по одному, а отвечайте после паузы во все три сокета.

[↑ К оглавлению](#toc)
