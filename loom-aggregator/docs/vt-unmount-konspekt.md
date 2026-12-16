# Virtual thread: как crm.find ждёт ответ и не занимает carrier thread

<a id="vt-oglavlenie"></a>

## Оглавление

- [Задача и код](#vt-zadacha)
- [Термины](#vt-terminy)
- [Почему вызовы идут по очереди](#vt-po-ocheredi)
- [Что делает метод handle](#vt-handle)
- [Что видно в стеке](#vt-stek)
- [Что показал эксперимент](#vt-eksperiment)
- [Что происходит внутри](#vt-vnutri)
  - [Unmount: order-vt уходит с carrier](#vt-unmount)
  - [Wake-up: ответ CRM будит order-vt](#vt-wakeup)
  - [Mount: carrier продолжает order-vt](#vt-mount)
  - [Кто за что отвечает](#vt-kto-za-chto)
- [Чего не делать: supplyAsync на thread pool из platform threads](#vt-supplyasync)
- [Правило](#vt-pravilo)
- [Тезисные выводы](#vt-vyvody)

---

<a id="vt-zadacha"></a>

## Задача и код

Ниже HTTP-запрос обрабатывается на **virtual thread**.

Метод `Thread.ofVirtual().start` создаёт **virtual thread** и запускает в нём лямбду.

Три действия идут внутри этой лямбды.

```java
class OrderController {

    void handle(long customerId) throws InterruptedException {
        Thread virtual = Thread.ofVirtual().start(() -> {
            Customer customer = crm.find(customerId);
            Order last = orders.last(customer);
            send(last);
        });
        virtual.join();
    }
}
```

Эту схему я проверил экспериментом на JDK 27. Результаты ниже.

---

<a id="vt-terminy"></a>

## Термины

Эти слова нужны, чтобы читать остальной текст.

- **platform thread**. Обычный поток Java. Это тонкая обёртка над потоком ОС, и планирует его операционная система.
- **virtual thread**. Лёгкий поток Java. Его планирует сама JVM, а не операционная система.
- **carrier thread**. Platform thread, на котором выполняется **virtual thread**. В нашем примере carrier называется `ForkJoinPool-1-worker-1`.
- **scheduler**. Планировщик, который раздаёт **virtual thread** свободным **carrier thread**. По умолчанию это **ForkJoinPool** планировщика в режиме FIFO. Его рабочие потоки и есть **carrier thread**, по умолчанию их столько, сколько ядер.
- **mount**. Момент, когда **virtual thread** становится на **carrier thread** и начинает выполняться.
- **unmount**. Момент, когда **virtual thread** сходит с **carrier thread**. Потом **carrier thread** берёт другую работу.
- **Continuation**. Объект JDK, который хранит остановленное выполнение **virtual thread**. Он умеет продолжать его с места остановки.
- **StackChunk**. Объект в куче Java. В нём лежат кадры стека остановленного **virtual thread**.
- **Poller**. Класс JDK, который запоминает, какой поток ждёт данные из какого сокета.
- **epoll**. Механизм Linux. Он сообщает, на каких сокетах появились данные.

---

<a id="vt-po-ocheredi"></a>

## Почему вызовы идут по очереди

Три вызова идут по очереди специально.

- Методу `orders.last(customer)` нужен клиент.
- Пока `crm.find(customerId)` не вернул клиента, загружать заказ рано.
- Если вызвать `orders.last` сразу, а `crm.find` потом бросит **exception**, запрос в систему заказов уже ушёл.
- Письмо в этом случае отправить нельзя.
- Система заказов поработала впустую.

---

<a id="vt-handle"></a>

## Что делает метод handle

- `Thread.ofVirtual().start` создаёт **virtual thread** и запускает лямбду.
- Этот **virtual thread** вызывает `crm.find(customerId)` и ищет клиента в CRM.
- Пока CRM не ответил, строка не заканчивается.
- **Virtual thread** делает **unmount** и освобождает **carrier thread**.
- Когда клиент получен, тот же **virtual thread** вызывает `orders.last(customer)` и загружает последний заказ.
- Затем тот же **virtual thread** вызывает `send(last)` и отправляет письмо.
- **callback** в `thenCompose` здесь не нужен. **Virtual thread** сам ждёт ответ CRM на строке `crm.find(customerId)`.

> **callback** — метод, который вызывают не сейчас, а когда закончится ожидание. В цепочке `CompletableFuture` это лямбды в `thenCompose` и `thenAccept`.

![Один virtual thread выполняет три вызова по очереди](images/vt01-order-sequence.png)

*Рис. 1. Все три вызова выполняет один и тот же virtual thread order-vt. Вызов orders.last начинается только после того, как crm.find вернул Customer.*

---

<a id="vt-stek"></a>

## Что видно в стеке

Легко подумать, что при остановке внутри `send` в стеке виден весь путь: `handle`, `crm.find`, `orders.last`, `send`. Это неверно, и эксперимент показал почему.

**Внутри send** в стеке **virtual thread** лежат только три кадра.

- `send`.
- Лямбда `lambda$handle$0`.
- `VirtualThread.run`.

Почему так.

- Вызовы `crm.find` и `orders.last` к этому моменту уже вернули результат.
- Кадры вернувшихся методов из стека исчезли.
- Метод `handle` вообще не лежит в стеке **virtual thread**. Он выполняется в **platform thread** `main`.
- Поток `main` ждёт в `virtual.join()`.

**Внутри crm.find** путь виден целиком. Для этого нужно остановиться внутри `crm.find`, пока он ждёт ответ. Thread dump, снятый в этот момент, показал для **virtual thread** `order-vt` такой стек, сверху вниз:

```text
VirtualThread.park
LockSupport.park
Poller.poll
NioSocketImpl.park
NioSocketImpl.implRead
Socket$SocketInputStream.read
HttpURLConnection.getInputStream
VtUnmountCheck.httpGet
CrmClient.find
lambda$handle$0
VirtualThread.run
```

Здесь `VtUnmountCheck` это класс моего эксперимента, а `CrmClient` это мой клиент CRM.

Поток `main` в том же dump выглядит так:

```text
Object.wait
Thread.join
OrderController.handle
VtUnmountCheck.main
```

![Стеки main, send и crm.find](images/vt02-stacks.png)

*Рис. 2. В стеке main виден handle, потому что handle выполняется в main. В стеке order-vt внутри send только три кадра, потому что crm.find и orders.last уже вернулись. Путь до чтения сокета виден только пока order-vt ждёт внутри crm.find.*

---

<a id="vt-eksperiment"></a>

## Что показал эксперимент

Как устроен эксперимент.

- Локальный HTTP-сервер работает на **platform threads**. CRM отвечает с задержкой около 500 мс, система заказов около 300 мс.
- Клиент читает ответ блокирующим вызовом из `HttpURLConnection`.
- Запуск идёт с параметром `-Djdk.virtualThreadScheduler.parallelism=1`. Это значит, что **scheduler** использует один **carrier thread**.
- Пока `order-vt` ждёт ответ CRM, второй **virtual thread** `second-vt` выполняет свою работу.

Реальный вывод. Имя **carrier thread** стоит после знака `@`.

```text
[   38 ms] VirtualThread[#39,order-vt]/runnable@ForkJoinPool-1-worker-1 | до crm.find
[  137 ms] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-1 | second-vt шаг 1 (cpu=1999999000000); состояние order-vt снаружи: VirtualThread[#39,order-vt]/waiting
[  547 ms] VirtualThread[#36,second-vt]/runnable@ForkJoinPool-1-worker-1 | second-vt шаг 5 (cpu=1999999000000); состояние order-vt снаружи: VirtualThread[#39,order-vt]/waiting
[  599 ms] VirtualThread[#39,order-vt]/runnable@ForkJoinPool-1-worker-1 | после crm.find -> Customer[id=1, name=Иван]
[  906 ms] VirtualThread[#39,order-vt]/runnable@ForkJoinPool-1-worker-1 | после orders.last -> Order[id=501, customerId=1, title=Ноутбук]
```

Что из этого следует.

- Все строки `order-vt` относятся к одному **virtual thread** с номером #39.
- Пока `order-vt` ждёт, его `toString` показывает `waiting` и не показывает **carrier thread**. Значит, он не смонтирован.
- В это время единственный **carrier thread** `ForkJoinPool-1-worker-1` выполняет `second-vt`.
- После ответа CRM продолжает тот же `order-vt`.

В одном из прогонов **carrier thread** после ожидания сменился:

```text
[  613 ms] VirtualThread[#39,order-vt]/runnable@ForkJoinPool-1-worker-1 | после crm.find -> Customer[id=1, name=Иван]
[  920 ms] VirtualThread[#39,order-vt]/runnable@ForkJoinPool-1-worker-2 | после orders.last -> Order[id=501, customerId=1, title=Ноутбук]
```

Вывод. Тот же **virtual thread** может продолжить на другом **carrier thread**. Параметр `parallelism=1` ограничивает число **carrier thread**, которые выполняют задачи одновременно. Но **ForkJoinPool** планировщика может заменить рабочий поток или временно добавить ещё один, поэтому имя `worker-N` после ожидания бывает другим.

Стек внутри `send` из того же вывода:

```text
at java.base/java.lang.Thread.getStackTrace(Thread.java:2219)
at VtUnmountCheck.send(VtUnmountCheck.java:80)
at VtUnmountCheck$OrderController.lambda$handle$0(VtUnmountCheck.java:66)
at java.base/java.lang.VirtualThread.run(VirtualThread.java:470)
```

Первая строка это сам вызов `getStackTrace`. Дальше идут `send`, лямбда и `VirtualThread.run`.

![Время работы order-vt, second-vt и carrier worker-1](images/vt03-timeline.png)

*Рис. 3. На временной шкале видно, что carrier worker-1 выполняет second-vt, пока order-vt ждёт ответ. Метки order-vt на carrier стоят только в моменты, когда он реально выполняется.*

---

<a id="vt-vnutri"></a>

## Что происходит внутри

Ниже вся цепочка для JDK 27 на Linux. Имена классов и методов я сверил с исходниками JDK.

<a id="vt-unmount"></a>

### Unmount: order-vt уходит с carrier

Что происходит, когда `crm.find` начинает ждать ответ.

- Чтение сокета доходит до метода `NioSocketImpl.park`. Он видит, что поток виртуальный, и вызывает `Poller.poll`.
- `Poller.poll` регистрирует сокет в **epoll**. Он также запоминает в своей таблице `map`, какой поток ждёт этот сокет.
- Затем `Poller.poll` вызывает `LockSupport.park`.
- Для **virtual thread** это превращается в `VirtualThread.park`.
- `VirtualThread.park` вызывает `yieldContinuation`, а тот вызывает `Continuation.yield`.
- Кадры стека **virtual thread** сохраняются в объектах **StackChunk** в куче Java.
- После этого срабатывает `VirtualThread.unmount`. Поле `carrierThread` становится `null`.
- **Carrier thread** свободен. Он берёт другой **virtual thread**. В эксперименте это `second-vt`.

![Unmount](images/vt04-unmount.png)

*Рис. 4. Слева стек order-vt внутри crm.find. При unmount его кадры уходят в StackChunk в куче Java. Carrier worker-1 в это время выполняет second-vt.*

<a id="vt-wakeup"></a>

### Wake-up: ответ CRM будит order-vt

Что происходит, когда данные пришли.

- Ответ CRM приходит в сокет. Сокет становится готов к чтению.
- **Platform thread** `Master-Poller` ждёт событий в **epoll**. Он замечает событие.
- `Master-Poller` будит `SubPoller`. Это **virtual thread**, который проверяет сокеты без блокировки.
- `SubPoller` находит готовый сокет и вызывает `Poller.polled`.
- `Poller.polled` достаёт из таблицы `map` поток `order-vt` и вызывает `LockSupport.unpark`.
- Для **virtual thread** это превращается в `VirtualThread.unpark`.
- `VirtualThread.unpark` вызывает `submitRunContinuation`.
- Этот метод кладёт в очередь `ForkJoinPool` задачу `runContinuation`. Очередь принадлежит **scheduler**.

`Master-Poller` нужен не всегда. `SubPoller` идёт к `Master-Poller` и паркуется, только когда событий нет. Если `SubPoller` в этот момент уже работает и опрашивает свой **epoll**, он найдёт готовый сокет сам, без `Master-Poller`. `SubPoller` сам является **virtual thread**, поэтому ему тоже нужен свободный **carrier thread**.

![Wake-up](images/vt05-wakeup.png)

*Рис. 5. Master-Poller замечает данные в epoll и будит SubPoller. Дальше цепочка вызовов Poller.polled, LockSupport.unpark и VirtualThread.unpark ставит задачу order-vt в очередь ForkJoinPool.*

<a id="vt-mount"></a>

### Mount: carrier продолжает order-vt

Что происходит, когда в очереди появилась задача.

- Свободный **carrier thread** берёт задачу из очереди `ForkJoinPool`.
- Он выполняет `VirtualThread.runContinuation`.
- Метод вызывает `VirtualThread.mount`. Поле `carrierThread` получает этого **carrier thread**.
- Затем метод вызывает `Continuation.run`.
- Кадры **virtual thread** возвращаются из **StackChunk** на стек **carrier thread**.
- Выполнение продолжается после строки `crm.find`. Вызывается `orders.last`.
- **Carrier thread** может оказаться другим. В одном прогоне это был `ForkJoinPool-1-worker-2`.

![Mount](images/vt06-mount.png)

*Рис. 6. Свободный carrier берёт задачу order-vt из очереди и вызывает Continuation.run. Кадры возвращаются из StackChunk на стек carrier, и выполнение идёт дальше после crm.find.*

<a id="vt-kto-za-chto"></a>

### Кто за что отвечает

**Continuation**

- Класс `jdk.internal.vm.Continuation`. В его Javadoc он назван одноразовой ограниченной continuation, то есть «A one-shot delimited continuation».
- Каждый **virtual thread** хранит свой объект в поле `cont`.
- Поле `target` хранит задачу, которая запускает лямбду из `Thread.ofVirtual().start`.
- Поле `tail` ссылается на **StackChunk**.
- Поле `mounted` показывает, стоит ли continuation сейчас на **carrier thread**.
- Метод `run` запускает задачу или продолжает её с места остановки.
- Статический метод `yield` останавливает выполнение и сохраняет кадры.

**StackChunk**

- Класс `jdk.internal.vm.StackChunk`. Объекты этого класса лежат в куче Java.
- Поля `parent`, `size`, `sp` и `bottom` описывают порцию стека. Сам стек JVM добавляет в объект после этих полей.
- При **unmount** кадры **virtual thread** сохраняются в **StackChunk**.
- При **mount** они возвращаются на стек **carrier thread**.

**Poller**

- Класс `sun.nio.ch.Poller`. Он запоминает пару: сокет и ждущий его поток.
- В JDK 27 на Linux по умолчанию работает режим `VTHREAD_POLLERS`.
- `Master-Poller` это **platform thread**. Он ждёт событий в **epoll**.
- `SubPoller-N` это **virtual thread**. Он вызывает `Poller.polled` для готовых сокетов.

**Кто будит поток**

- Будит поток вызов `LockSupport.unpark`, который делает `Poller.polled`.
- Для **virtual thread** он превращается в `VirtualThread.unpark` и `submitRunContinuation`.

**Scheduler**

- Это `ForkJoinPool`, созданный в `VirtualThread.createDefaultScheduler`.
- Его рабочие потоки `ForkJoinPool-1-worker-N` и есть **carrier thread**.

---

<a id="vt-supplyasync"></a>

## Чего не делать: supplyAsync на thread pool из platform threads

Не вызывать `crm.find(customerId)` внутри `supplyAsync`, если вторым аргументом передан **thread pool** из **platform threads**, например `Executors.newFixedThreadPool(8)`.

- **Платформенный поток 1** из этого **thread pool** вызовет `crm.find` и будет стоять, пока CRM не ответит.
- Platform thread не умеет делать **unmount**. Поток ОС всё это время занят ожиданием.
- Пока **платформенный поток 1** ждёт, он не возьмёт другой HTTP-запрос. Цепочка `CompletableFuture` в этом случае не экономит потоки.

---

<a id="vt-pravilo"></a>

## Правило

На **virtual threads** поиск клиента, загрузку заказа и отправку письма пишут обычными вызовами подряд внутри `Thread.ofVirtual().start`.

Цепочку `CompletableFuture` ради экономии потоков не оставляют.

---

<a id="vt-vyvody"></a>

## Тезисные выводы

- Один **virtual thread** выполняет `crm.find`, `orders.last` и `send` по очереди. Это подтверждено экспериментом.
- Пока `crm.find` ждёт ответ, **virtual thread** делает **unmount**, и **carrier thread** выполняет другую работу.
- Кадры стека на это время лежат в **StackChunk** в куче Java.
- Ответ CRM замечает `SubPoller`: сам или после того, как его разбудил `Master-Poller`. Дальше `LockSupport.unpark` ставит задачу в очередь **scheduler**.
- Свободный **carrier thread** выполняет **mount** и продолжает `order-vt` после `crm.find`. Это может быть другой **carrier thread**.
- Внутри `send` в стеке нет `handle`, `crm.find` и `orders.last`.
- Путь до чтения сокета виден только внутри `crm.find`, пока поток ждёт.
