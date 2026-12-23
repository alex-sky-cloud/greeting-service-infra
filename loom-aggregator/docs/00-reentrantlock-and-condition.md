# 00. ReentrantLock и Condition

Продолжение урока [00. ReentrantLock](00-reentrantlock.md).

Этот документ разбирает **Condition**: методы `await` и `signal`. Отдельно — покупка автомобиля: два **Condition**, **ReentrantLock** и `return` остатка на счёте.

Рисунок к **Condition** лежит в этом файле.

<a id="l0-oglavlenie"></a>

## Оглавление

- [Condition: await и signal](#l0-condition)
- [return остатка: склад и счёт](#l0-offer)

---

<a id="l0-condition"></a>

## Condition: await и signal

### Задача

Склад упаковывает оплаченные заказы. 
- Сначала оплаченный заказ попадает на стол. Потом поток с задачей класса `Packer` забирает заказ из очереди `orders`, упаковывает его и берёт следующий. На столе помещаются два заказа.

В программе стол — это объект класса `PackingTable`. Заказы на столе хранит его поле `orders`, очередь типа `Deque<String>`. Один элемент очереди `orders` — один заказ, то есть строка с номером заказа, например `order-1`.

- Класс `Checkout` описывает задачу для потока: положить один оплаченный заказ в очередь `orders`. 
- Класс `Packer` описывает задачу для потока: забрать заказ из очереди `orders` и упаковать его. 

- Это не потоки. **Поток** — отдельный объект. 
  - Его создаёт метод `main` класса `PackingDemo` и передаёт ему задачу: `new Checkout(...)` или `new Packer(...)`. 
  - Поток выполняет эту задачу через метод `run`.

Имя потоку тоже даёт метод `main`: 
 - `Checkout-1`, `Checkout-5`, `Packer-1`, `Packer-2`. 
 - Имя совпадает с классом задачи, чтобы в логе было видно, какую задачу поток выполняет. 
 - Каждый такой поток — **virtual thread**.

- **producer** — поток, который выполняет задачу класса `Checkout`.
  - **Пример**: метод `main` запускает поток так: `Thread.ofVirtual().name("Checkout-1").start(new Checkout(table, "order-1"))`.
    - Поток `Checkout-1` входит в метод `run` класса `Checkout` и вызывает `table.put(orderId)`.
    - Если очередь `orders` уже содержит два заказа, поток `Checkout-1` ждёт, пока поток, который выполняет задачу класса `Packer`, заберёт заказ из очереди `orders`.

- **consumer** — `поток`, который выполняет задачу класса `Packer`.
  - **Пример**: метод `main` запускает поток так: `Thread.ofVirtual().name("Packer-1").start(new Packer(table, packed))`.
    - Поток `Packer-1` входит в метод `run` класса `Packer`, забирает заказ из очереди `orders` и упаковывает его `300 мс`.
    - Если очередь `orders` пуста, поток `Packer-1` ждёт, пока `поток`, который выполняет задачу класса `Checkout`, добавит новый заказ.

Дальше в тексте поток называется по имени, которое ему дал метод `main`. 
 - Поток `Checkout-1` выполняет задачу класса `Checkout`. 
 - Поток `Packer-1` выполняет задачу класса `Packer`. 
 - Когда номер потока не важен, пишется полностью: поток, который выполняет задачу класса `Checkout`.

**Очередь** `orders` общая для всех потоков. Поэтому очередь `orders` защищает один **lock**.

Кроме защиты от одновременного изменения, потокам нужно ждать двух разных событий:

 - поток, который выполняет задачу класса `Packer`, ждёт события «в очереди `orders` появился заказ»;
 - поток, который выполняет задачу класса `Checkout`, ждёт события «в очереди `orders` освободилось место».

Для каждого события программа создаёт свой объект **Condition**.

**Condition**

> **Condition** — объект ожидания, связанный с **lock**. 
> 
> Его создаёт метод `lock.newCondition()`.
> 
> У каждого объекта **Condition** есть своя очередь спящих потоков.
> 
> Поток вызывает у **Condition** метод `await` и спит в очереди этого **Condition**, пока другой поток не вызовет у того же **Condition** метод `signal`.

### Код

Полный код примера лежит в папке [`reentrantlock/condition`](../src/main/java/ru/interview/loom/reentrantlock/condition/) проекта `loom-aggregator`. 
 - Классы этой папки используют только друг друга и не зависят от классов других уроков.

Ниже в блоках кода показаны только поля и методы, в которых работают **lock** и **Condition**. Остальной код смотрите в файлах по ссылкам.

| Класс | Что описывает класс |
|---|---|
| [`PackingTable`](../src/main/java/ru/interview/loom/reentrantlock/condition/PackingTable.java) | Стол упаковки. Класс хранит заказы в очереди `orders`. Метод `put` добавляет заказ в очередь `orders`, метод `take` забирает заказ из очереди `orders`. Оба метода берут `lock`. Поток, который кладёт заказ, при заполненной очереди `orders` ждёт в очереди объекта из поля `spaceWaitQueue`. Поток, который забирает заказ, при пустой очереди `orders` ждёт в очереди объекта из поля `orderWaitQueue`. |
| [`Packer`](../src/main/java/ru/interview/loom/reentrantlock/condition/Packer.java) | Задачу для потока: забрать заказ из очереди `orders`, упаковать его и взять следующий. Это не поток, это **consumer**. Метод `main` класса `PackingDemo` создаёт поток и передаёт ему эту задачу. |
| [`Checkout`](../src/main/java/ru/interview/loom/reentrantlock/condition/Checkout.java) | Задачу оформления одного оплаченного заказа для потока, то есть **producer**. Это не поток. Метод `run` вызывает `put`. Метод `main` класса `PackingDemo` создаёт поток и передаёт ему эту задачу. |
| [`PackingDemo`](../src/main/java/ru/interview/loom/reentrantlock/condition/PackingDemo.java) | Запуск примера. Метод `main` создаёт стол и запускает **virtual threads**. Каждому потоку метод `main` передаёт задачу класса `Packer` или класса `Checkout`. |
| [`PackingLog`](../src/main/java/ru/interview/loom/reentrantlock/condition/PackingLog.java) | Вывод в консоль. Метод `log` печатает время от старта, имя потока и сообщение. |

#### Поля класса PackingTable: один lock и два Condition

Код из класса [`PackingTable`](../src/main/java/ru/interview/loom/reentrantlock/condition/PackingTable.java):

```java
private final ReentrantLock lock = new ReentrantLock();

/** Данное поле — очередь потоков, которые ждут появления заказа в очереди orders. */
private final Condition orderWaitQueue = lock.newCondition();

/** Данное поле — очередь потоков, которые ждут свободное место в очереди orders. */
private final Condition spaceWaitQueue = lock.newCondition();

private final Deque<String> orders = new ArrayDeque<>();

/** Наибольшее число заказов, которое может лежать в очереди orders. */
private final int capacity;
```

Что хранит каждое поле.

- `orders` — поле класса `PackingTable`, очередь заказов, тип `Deque<String>`.
  - Один элемент очереди `orders` — один заказ, например `order-1`.
- `capacity` — поле класса `PackingTable`, тип `int`.
  - Поле `capacity` хранит наибольшее число заказов, которое может лежать в очереди `orders`.
  - В примере поле `capacity` равно 2. Это не число заказов в очереди прямо сейчас, а предел очереди `orders`.
- `lock` — поле класса `PackingTable`, объект `ReentrantLock`.
  - `lock` защищает очередь `orders`: в каждый момент очередь `orders` меняет только один поток.
  - У `lock` есть своя очередь. В ней спят потоки, которые вызвали `lock.lock()`, пока `lock` держал другой поток.
- `orderWaitQueue` — поле класса `PackingTable`.
  - Тип поля — `Condition`. В поле лежит объект **Condition**, который создал вызов `lock.newCondition()`.
  - Данное поле — очередь потоков, которые ждут появления заказа в очереди `orders`.
- `spaceWaitQueue` — поле класса `PackingTable`.
  - Тип поля — `Condition`. В поле лежит объект **Condition**, который создал вызов `lock.newCondition()`.
  - Данное поле — очередь потоков, которые ждут свободное место в очереди `orders`.

Дальше в методах `put` и `take` имена `spaceWaitQueue`, `orderWaitQueue` и `capacity` — это те же поля класса `PackingTable`. Описание каждого поля смотрите в этом списке.

Оба **Condition** создаёт метод `newCondition()` одного и того же объекта `lock`. Однако каждый вызов `lock.newCondition()` создаёт новый объект. Поэтому поле `orderWaitQueue` и поле `spaceWaitQueue` хранят два разных объекта, и у каждого из них своя очередь спящих потоков.

Общее у поля `orderWaitQueue` и поля `spaceWaitQueue` одно: оба объекта связаны с одним `lock`. Поэтому метод `await` у поля `orderWaitQueue` и метод `await` у поля `spaceWaitQueue` отпускают именно этот `lock`.

Итого у стола три очереди потоков: очередь `lock`, очередь поля `orderWaitQueue` и очередь поля `spaceWaitQueue`.

#### Метод put: поток, который выполняет задачу класса Checkout, добавляет заказ в очередь orders

Код из класса [`PackingTable`](../src/main/java/ru/interview/loom/reentrantlock/condition/PackingTable.java):

```java
public void put(String orderId) throws InterruptedException {
    lock.lock();
    try {
        /**
         * Цикл проверяет, заполнена ли очередь orders до предела поля capacity.
         */
        while (orders.size() == capacity) {
            PackingLog.log("очередь orders заполнена, " + orderId + " ждёт: вызываю spaceWaitQueue.await()");

            /**
             * Поток, который взял lock, встаёт в очередь объекта из поля spaceWaitQueue.
             * Эта очередь хранит потоки, которые ждут свободное место в очереди orders.
             */
            spaceWaitQueue.await();
        }

        orders.addLast(orderId);
        PackingLog.log("добавил " + orderId + " в orders, размер " + orders.size() + ": вызываю orderWaitQueue.signal()");

        /**
         * В очереди orders появился элемент (заказ).
         * Будим поток из очереди объекта из поля orderWaitQueue.
         * Этот поток в методе take попытается взять lock, чтобы забрать из очереди orders появившийся элемент (заказ).
         */
        orderWaitQueue.signal();
    } finally {
        lock.unlock();
    }
}
```

Класс `Checkout` сам метод `put` не вызывает. Поток, которому метод `main` передал задачу класса `Checkout`, вызывает метод `put`. Параметр `orderId` — номер заказа, например `order-5`.

**Строка `lock.lock()`.**

Допустим, в метод `put` одновременно вошли десять потоков, и каждый из них выполняет задачу класса `Checkout`.

1. Первый поток, который выполняет задачу класса `Checkout`, например `Checkout-1`, вызывает `lock.lock()` и берёт `lock`.
2. Остальные девять потоков, которые выполняют задачу класса `Checkout`, тоже вызывают `lock.lock()`. Однако `lock` уже держит поток `Checkout-1`. Поэтому метод `lock()` не возвращает управление этим девяти потокам. Каждый из них встаёт в очередь `lock` и засыпает.
3. Спящий поток не перескакивает строку `lock.lock()` и не уходит выполнять другие методы. Поток выполняет команды строго по порядку. Следующая команда для него — вход в блок `try`, и поток доберётся до неё только после того, как получит `lock`.
4. Метод `take` берёт тот же `lock`. Поэтому поток, который выполняет задачу класса `Packer`, который в это время вызвал `take`, тоже встаёт в очередь `lock` и ждёт.

Значит, в блок `try` заходит только поток, который взял `lock`. Пока этот поток не вызовет `unlock` или `await`, ни один другой поток не выполняет код внутри `put` и `take`.

**Цикл `while (orders.size() == capacity)`.**

Цикл проверяет, заполнена ли очередь `orders` до предела поля `capacity`. Поле `capacity` — это поле класса `PackingTable`. Описание поля смотрите выше. В примере поле `capacity` равно 2, поэтому в очереди `orders` могут лежать самое большее два заказа.

- Если в очереди `orders` меньше двух заказов, условие ложно. Поток, который взял `lock`, сразу переходит к строке `orders.addLast(orderId)`.
- Если в очереди `orders` уже два заказа, очередь заполнена. Поток, который взял `lock`, выполняет тело цикла: печатает сообщение в лог и вызывает `await` у поля `spaceWaitQueue`.

**Строка `spaceWaitQueue.await()`.**

Имя `spaceWaitQueue` здесь — поле класса `PackingTable`. Описание поля смотрите выше. Тип поля — `Condition`. Это не отдельный тип данных с именем `spaceWaitQueue`: тип — `Condition`, а объект **Condition** лежит в поле `spaceWaitQueue`.

Метод `await` помещает поток в очередь объекта из поля `spaceWaitQueue`. Эта очередь хранит потоки, которые ждут свободное место в очереди `orders`. Метод `await` делает три действия.

1. Метод `await` ставит поток, который выполняет задачу класса `Checkout`, в очередь объекта из поля `spaceWaitQueue`.
2. Метод `await` отпускает `lock`. Поэтому поток, который выполняет задачу класса `Packer`, из очереди `lock` может взять `lock`, войти в метод `take` и забрать заказ из очереди `orders`.
3. Метод `await` усыпляет поток, который выполняет задачу класса `Checkout`.

Поток, который выполняет задачу класса `Checkout`, попал в очередь поля `spaceWaitQueue`, потому что сам вызвал `await` у объекта из этого поля. Другого способа попасть в очередь поля `spaceWaitQueue` нет.

Поток, который выполняет задачу класса `Checkout`, спит, пока поток, который выполняет задачу класса `Packer`, не вызовет `signal` у поля `spaceWaitQueue` в методе `take`. После этого поток, который выполняет задачу класса `Checkout`, дожидается `lock`, выходит из `await` и снова проверяет условие цикла `while`.

**Строка `orders.addLast(orderId)`.**

Поток, который выполняет задачу класса `Checkout`, добавляет номер заказа в конец очереди `orders`. Теперь очередь `orders` содержит на один заказ больше.

**Строка `orderWaitQueue.signal()`.**

Имя `orderWaitQueue` здесь — поле класса `PackingTable`. Описание поля смотрите выше. Поток, который выполняет задачу класса `Checkout`, только что положил в очередь `orders` элемент (заказ).

Метод `signal` будит поток из очереди объекта из поля `orderWaitQueue`. Этот поток раньше вошёл в метод `take`, увидел пустую очередь `orders` и вызвал `await`. Теперь разбуженный поток попытается взять `lock`, чтобы забрать из очереди `orders` появившийся элемент (заказ).

Метод `signal` берёт из очереди объекта из поля `orderWaitQueue` поток, который спит дольше всех, и переносит его в очередь `lock`. Если эта очередь пуста, метод `signal` ничего не делает.

Поток, который выполняет задачу класса `Checkout`, вызывает `signal` у поля `orderWaitQueue`, а не у поля `spaceWaitQueue`. Вызов `signal` у поля `spaceWaitQueue` перебирал бы только очередь объекта из поля `spaceWaitQueue`, где спят другие потоки, которые выполняют задачу класса `Checkout`. Поток из очереди объекта из поля `orderWaitQueue` такой вызов не разбудил бы.

**Блок `finally` и `lock.unlock()`.**

Метод `put` ничего не возвращает (`void`). Поэтому поток, который выполняет задачу класса `Checkout`, выполняет `finally` после последней инструкции блока `try`, то есть после `orderWaitQueue.signal()`. Если внутри `try` возникло исключение, например `InterruptedException` из `await`, поток тоже выполняет `finally`.

Метод `unlock` освобождает `lock`. Теперь первый поток из очереди `lock` просыпается и берёт `lock`.

#### Метод take: поток, который выполняет задачу класса Packer, забирает заказ из очереди orders

Код из класса [`PackingTable`](../src/main/java/ru/interview/loom/reentrantlock/condition/PackingTable.java):

```java
public String take() throws InterruptedException {
    lock.lock();
    try {
        /**
         * Цикл проверяет, пуста ли очередь orders.
         */
        while (orders.isEmpty()) {
            PackingLog.log("очередь orders пуста: вызываю orderWaitQueue.await()");

            /**
             * Поток, который взял lock, встаёт в очередь объекта из поля orderWaitQueue.
             * Эта очередь хранит потоки, которые ждут появления заказа в очереди orders.
             */
            orderWaitQueue.await();
        }

        String orderId = orders.removeFirst();
        PackingLog.log("взял " + orderId + " из orders, размер " + orders.size() + ": вызываю spaceWaitQueue.signal()");

        /**
         * В очереди orders освободилось место.
         * Будим поток из очереди объекта из поля spaceWaitQueue.
         * Этот поток в методе put попытается взять lock, чтобы положить в очередь orders свой элемент (заказ).
         */
        spaceWaitQueue.signal();

        return orderId;
    } finally {
        lock.unlock();
    }
}
```

Класс `Packer` сам метод `take` не вызывает. Поток, которому метод `main` передал задачу класса `Packer`, вызывает метод `take`. Метод `take` устроен зеркально методу `put`.

**Строка `lock.lock()`.**

Поток, который выполняет задачу класса `Packer`, берёт тот же `lock`, что и метод `put`. Если `lock` держит другой поток, поток, который выполняет задачу класса `Packer`, встаёт в очередь `lock` и спит. В блок `try` заходит только поток, который взял `lock`.

**Цикл `while (orders.isEmpty())`.**

Цикл проверяет, пуста ли очередь `orders`. Если очередь `orders` пуста, забирать нечего. Поток, который взял `lock`, выполняет тело цикла и вызывает `await` у поля `orderWaitQueue`.

**Строка `orderWaitQueue.await()`.**

Имя `orderWaitQueue` здесь — поле класса `PackingTable`. Описание поля смотрите выше. Тип поля — `Condition`. В поле лежит объект **Condition**. Метод `await` помещает поток в очередь этого объекта. Эта очередь хранит потоки, которые ждут появления заказа в очереди `orders`.

Метод `await` ставит поток, который выполняет задачу класса `Packer`, в очередь объекта из поля `orderWaitQueue`, отпускает `lock` и усыпляет поток. Поэтому поток, который выполняет задачу класса `Checkout`, может взять `lock` и войти в метод `put`.

Поток, который выполняет задачу класса `Packer`, попал в очередь поля `orderWaitQueue`, потому что сам вызвал `await` у объекта из этого поля. Поток, который выполняет задачу класса `Packer`, спит, пока поток, который выполняет задачу класса `Checkout`, не вызовет `signal` у поля `orderWaitQueue` в методе `put`.

**Строка `orders.removeFirst()`.**

Поток, который выполняет задачу класса `Packer`, забирает первый заказ из очереди `orders`. Теперь в очереди `orders` есть свободное место.

**Строка `spaceWaitQueue.signal()`.**

Имя `spaceWaitQueue` здесь — поле класса `PackingTable`. Описание поля смотрите выше. Поток, который выполняет задачу класса `Packer`, только что забрал из очереди `orders` элемент (заказ). В очереди `orders` освободилось место.

Метод `signal` будит поток из очереди объекта из поля `spaceWaitQueue`. Этот поток раньше вошёл в метод `put`, увидел заполненную очередь `orders` и вызвал `await`. Теперь разбуженный поток попытается взять `lock`, чтобы положить в очередь `orders` свой элемент (заказ).

Метод `signal` берёт из очереди объекта из поля `spaceWaitQueue` один такой поток и переносит его в очередь `lock`. Если эта очередь пуста, метод `signal` ничего не делает.

**Строка `return orderId` внутри `try`.**

Метод `take` возвращает значение прямо из блока `try`. Блок `finally` при этом всё равно выполняется. Порядок такой.

1. Поток, который выполняет задачу класса `Packer`, вычисляет значение для `return`, то есть номер заказа из переменной `orderId`.
2. Поток, который выполняет задачу класса `Packer`, выполняет блок `finally` и вызывает `lock.unlock()`.
3. Только после этого метод `take` возвращает номер заказа в метод `run` класса `Packer`.

Значит, метод `run` класса `Packer` получает номер заказа уже после того, как `lock` освобождён. Упаковка заказа 300 мс идёт без `lock`, и в это время другие потоки могут работать с очередью `orders`.

#### Метод packersWaiting: мониторинг очереди orderWaitQueue

Код из класса [`PackingTable`](../src/main/java/ru/interview/loom/reentrantlock/condition/PackingTable.java):

```java
/**
 * Возвращает оценку, сколько потоков сейчас припаркованы в очереди объекта из поля orderWaitQueue.
 *
 * Стол упаковки кладёт и забирает заказы без этого метода. Метод packersWaiting
 * нужен, чтобы снаружи увидеть состояние очереди ожидания, а не чтобы положить или забрать заказ.
 *
 * Поток попадает в эту очередь, когда вызывает метод take, видит пустую очередь orders
 * и вызывает await. Для виртуального потока сон в await — это park.
 *
 * Имя packersWaiting в этом примере указывает на потоки с задачей Packer:
 * забрать заказ из очереди orders, упаковать его и взять следующий.
 *
 * Число приблизительное и служит только верхней границей: поток может выйти из ожидания
 * из-за interrupt или таймаута. По этому числу нельзя решать, класть заказ в очередь orders или нет.
 *
 * Метод сначала берёт lock, потому что getWaitQueueLength можно вызывать
 * только пока поток держит этот lock. Затем метод спрашивает у lock,
 * сколько потоков ждут у объекта из поля orderWaitQueue.
 *
 * @return оценка числа потоков в очереди объекта из поля orderWaitQueue
 */
public int packersWaiting() {
    lock.lock();
    try {
        return lock.getWaitQueueLength(orderWaitQueue);
    } finally {
        lock.unlock();
    }
}
```

Метод `put` кладёт заказ. Метод `take` забирает заказ. Стол упаковки может работать без `packersWaiting`. Этот метод только смотрит, сколько потоков сейчас припаркованы в очереди объекта из поля `orderWaitQueue`.

Имя `packersWaiting` в этом примере указывает на потоки с задачей класса `Packer`: забрать заказ из очереди `orders`, упаковать его и взять следующий.

Число приблизительное. Метод `getWaitQueueLength` в JDK предназначен для наблюдения за состоянием. По этому числу нельзя решать, класть заказ или нет.

Как метод `main` пользуется этим взглядом, разобрано ниже, в разделе про класс `PackingDemo`. Там же разобран цикл `while` и вызов `Thread.onSpinWait()`.

#### Как потоки попадают в очереди lock, orderWaitQueue и spaceWaitQueue

У стола три очереди. Имена `orderWaitQueue` и `spaceWaitQueue` — поля класса `PackingTable`. Описание полей смотрите выше. Поток попадает в каждую очередь только своим путём.

| Очередь | Какой поток в ней спит | Почему поток туда попал | Кто переносит поток дальше |
|---|---|---|---|
| очередь `lock` | любой поток | Поток вызвал `lock.lock()`, когда `lock` держал другой поток. Или метод `signal` перенёс поток из очереди **Condition**. | Метод `unlock`: после него первый поток из очереди `lock` берёт `lock`. |
| очередь поля `orderWaitQueue` | только поток, который выполняет задачу класса `Packer` | Поток, который выполняет задачу класса `Packer`, в методе `take` увидел пустую очередь `orders` и вызвал `await` у поля `orderWaitQueue`. | Поток, который выполняет задачу класса `Checkout`, вызывает `signal` у поля `orderWaitQueue` в методе `put`. |
| очередь поля `spaceWaitQueue` | только поток, который выполняет задачу класса `Checkout` | Поток, который выполняет задачу класса `Checkout`, в методе `put` увидел заполненную очередь `orders` и вызвал `await` у поля `spaceWaitQueue`. | Поток, который выполняет задачу класса `Packer`, вызывает `signal` у поля `spaceWaitQueue` в методе `take`. |

Поток, который выполняет задачу класса `Packer`, никогда не вызывает `await` у поля `spaceWaitQueue`. Поток, который выполняет задачу класса `Checkout`, никогда не вызывает `await` у поля `orderWaitQueue`. Поэтому в очереди поля `orderWaitQueue` спят только потоки, которые выполняют задачу класса `Packer`. В очереди поля `spaceWaitQueue` спят только потоки, которые выполняют задачу класса `Checkout`. Благодаря этому `signal` будит именно тот поток, которому нужно событие.

Если бы потоки с обеими задачами спали в очереди одного **Condition**, `signal` мог бы разбудить не тот поток. Например, поток, который выполняет задачу класса `Checkout`, добавил заказ и разбудил другой поток с той же задачей. Этот поток увидел бы заполненную очередь `orders` и снова уснул, а поток, который выполняет задачу класса `Packer`, продолжал бы спать.

#### Класс Packer: забрать заказ, упаковать, взять следующий

Код из класса [`Packer`](../src/main/java/ru/interview/loom/reentrantlock/condition/Packer.java):

```java
@Override
public void run() {
    try {
        while (true) {
            /**
             * Если очередь orders пуста, метод take помещает поток в очередь объекта из поля orderWaitQueue.
             */
            String orderId = table.take();

            /**
             * Упаковать заказ. Поток в эти 300 мс не держит lock.
             */
            Thread.sleep(PACKING_MILLIS);
            PackingLog.log("упаковал " + orderId);

            /**
             * Сообщаем барьеру packed: этот заказ уже упакован.
             */
            packed.countDown();
        }
    } catch (InterruptedException interruption) {
        PackingLog.log("ожидание следующего заказа прервано");
    }
}
```

Поток, которому метод `main` передал задачу `new Packer(table, packed)`, выполняет метод `run` класса `Packer`. В логе этот поток называется `Packer-1`.

1. Поток, который выполняет задачу класса `Packer`, вызывает `table.take()` и получает номер заказа. Если очередь `orders` пуста, поток, который выполняет задачу класса `Packer`, спит внутри `take` в очереди поля `orderWaitQueue`.
2. Поток, который выполняет задачу класса `Packer`, упаковывает заказ. В примере упаковку заменяет `Thread.sleep` на 300 мс. В это время поток не держит `lock`.
3. Поток, который выполняет задачу класса `Packer`, вызывает `packed.countDown()`. Объект `packed` — барьер `CountDownLatch` на `ORDERS` упаковок. Число `ORDERS` равно 5: столько заказов положат в очередь `orders` за весь пример, это не вместимость стола `capacity`. Каждый `countDown` сообщает барьеру, что этот заказ уже упакован. Метод `main` стоит на `packed.await()` и идёт дальше, когда барьер дошёл до нуля.
4. Поток, который выполняет задачу класса `Packer`, повторяет цикл.

Цикл `while (true)` сам не заканчивается. Метод `main` вызывает `interrupt()` у потока, который выполняет задачу класса `Packer`. Тогда ожидание следующего заказа прерывается, метод `await` внутри `take` бросает `InterruptedException`, и метод `run` выходит из цикла.

#### Класс Checkout: оформление заказа (producer)

Код из класса [`Checkout`](../src/main/java/ru/interview/loom/reentrantlock/condition/Checkout.java):

```java
@Override
public void run() {
    try {
        /**
         * Если очередь orders заполнена, метод put помещает поток в очередь объекта из поля spaceWaitQueue.
         */
        table.put(orderId);
    } catch (InterruptedException interruption) {
        PackingLog.log("оформление " + orderId + " отменено");
    }
}
```

Поток, которому метод `main` передал задачу `new Checkout(table, "order-5")`, выполняет метод `run` класса `Checkout`. В логе этот поток называется `Checkout-5`. Поле `orderId` хранит номер заказа, например `order-5`.

Поток, который выполняет задачу класса `Checkout`, вызывает `table.put(orderId)`. Если очередь `orders` заполнена, поток, который выполняет задачу класса `Checkout`, спит внутри `put` в очереди поля `spaceWaitQueue`, пока поток, который выполняет задачу класса `Packer`, не заберёт заказ.

#### Класс PackingDemo: где создаются virtual threads

Код из метода `main` класса [`PackingDemo`](../src/main/java/ru/interview/loom/reentrantlock/condition/PackingDemo.java):

```java
/**
 * Создаём потоки с задачей Packer.
 * Имя потока — имя класса задачи плюс номер.
 */
List<Thread> packers = new ArrayList<>();
for (int number = 1; number <= PACKERS; number++) {
    Thread packer = Thread.ofVirtual().name("Packer-" + number).start(new Packer(table, packed));
    packers.add(packer);

    /**
     * Цикл опрашивает метод packersWaiting.
     * Метод packersWaiting отвечает, сколько потоков спят в очереди объекта из поля orderWaitQueue.
     * Эти потоки ждут, пока в очереди orders появится заказ, чтобы его забрать.
     * Цикл нужен затем, чтобы main не создал следующий поток, пока предыдущий ещё не спит в ожидании заказа.
     */
    while (table.packersWaiting() < number) {
        Thread.onSpinWait();
    }
}

/**
 * Создаём потоки с задачей Checkout: каждый кладёт один заказ в очередь orders.
 */
List<Thread> checkouts = new ArrayList<>();
for (int number = 1; number <= ORDERS; number++) {
    Thread checkout = Thread.ofVirtual().name("Checkout-" + number).start(new Checkout(table, "order-" + number));
    checkouts.add(checkout);

    Thread.sleep(CHECKOUT_GAP_MILLIS);
}

/**
 * Метод join говорит методу main: подожди, пока этот поток закончит класть заказ.
 */
for (Thread checkout : checkouts) {
    checkout.join();
}

/**
 * Метод packed.await() держит метод main здесь, пока не упакованы все пять заказов.
 * join у потоков с задачей Checkout этого не даёт: заказ уже лежит в очереди orders, его ещё не упаковали.
 */
packed.await();

/**
 * Потоки с задачей Packer крутятся в while (true): забрать заказ, упаковать, взять следующий.
 * После пятой упаковки они снова ждут заказ, которого уже не будет.
 * Метод interrupt прерывает это ожидание, чтобы метод run вышел из цикла.
 */
for (Thread packer : packers) {
    packer.interrupt();
}

/**
 * Метод join говорит методу main: подожди, пока эти потоки закончатся после interrupt.
 */
for (Thread packer : packers) {
    packer.join();
}
```

Метод `main` создаёт стол на два заказа и запускает потоки в два этапа. Сначала потоки с задачей класса `Packer`, потом потоки с задачей класса `Checkout`.

**Цикл `while (table.packersWaiting() < number)`.**

Цикл опрашивает метод `packersWaiting`. Метод `packersWaiting` отвечает, сколько потоков спят в очереди объекта из поля `orderWaitQueue`.

Очередь объекта из поля `orderWaitQueue` — это не очередь заказов `orders`. В ней спят потоки, которым нечего забирать. Эти потоки ждут, пока в очереди `orders` появится заказ, чтобы его забрать.

Цикл нужен не ради самой проверки числа. Метод `main` должен не создавать следующий поток, пока предыдущий ещё не спит в ожидании заказа. Иначе оба потока побегут к пустой очереди `orders` одновременно. Тогда первым ждать заказ может начать поток, которого метод `main` создал вторым. Вывод программы и рисунок 7 разбирают другой случай: первым заказа ждёт поток с именем `Packer-1`. Имя задаёт вызов `.name("Packer-" + number)`. Класс `Packer` описывает задачу. Поток выполняет эту задачу.

1. Метод `main` создаёт **virtual thread** с именем `Packer-1`. Переменная `number` равна 1. Цикл опрашивает `packersWaiting`, пока ответ меньше 1. Как только один поток спит в ожидании заказа, цикл заканчивается.
2. Метод `main` создаёт **virtual thread** с именем `Packer-2`. Переменная `number` равна 2. Цикл опрашивает `packersWaiting`, пока ответ меньше 2. Как только в ожидании заказа спят уже два потока, цикл заканчивается. Первым из них стоит поток с именем `Packer-1`.

**Строка `Thread.onSpinWait()`.**

Тело цикла заказы не кладёт. Метод `onSpinWait` говорит виртуальной машине: вызывающий поток крутится и ждёт, пока изменится число спящих. Виртуальная машина может выполнить такой цикл экономнее. Без вызова `onSpinWait` цикл остаётся правильным.

Дальше метод `main` создаёт пять **virtual thread** от `Checkout-1` до `Checkout-5` с паузой 20 мс между ними. Каждый поток выполняет задачу `new Checkout(table, "order-N")`, где `N` — номер заказа.

Метод `join` у потоков с задачей `Checkout` говорит методу `main`: подожди, пока эти потоки закончат класть заказ. Это ещё не конец упаковки.

Метод `packed.await()` держит метод `main` здесь, пока не упакованы все пять заказов. Поток с задачей класса `Packer` забирает заказ из очереди `orders`, упаковывает его и вызывает `packed.countDown()`. Пять вызовов `countDown` значат: пять заказов уже упакованы.

После этого потоки с задачей `Packer` снова ждут следующий заказ. Следующего заказа уже не будет. Цикл `for` вызывает `interrupt()` у этих потоков, чтобы прервать ожидание и выйти из `while (true)`. Следующий цикл `join` говорит методу `main`: подожди, пока эти потоки действительно закончатся.

#### Запуск и вывод

```bash

cd /d/Project_infra/greeting-service-infra/loom-aggregator
javac -encoding UTF-8 -d out src/main/java/ru/interview/loom/reentrantlock/condition/*.java
java -Dstdout.encoding=UTF-8 -cp out ru.interview.loom.reentrantlock.condition.PackingDemo
```

Вывод `PackingDemo`:

```text
[   0 мс] Packer-1   | очередь orders пуста: вызываю orderWaitQueue.await()
[  27 мс] Packer-2   | очередь orders пуста: вызываю orderWaitQueue.await()
[  28 мс] main       | в очереди orderWaitQueue спят потоков: 2
[  31 мс] Checkout-1 | добавил order-1 в orders, размер 1: вызываю orderWaitQueue.signal()
[  31 мс] Packer-1   | взял order-1 из orders, размер 0: вызываю spaceWaitQueue.signal()
[  50 мс] Checkout-2 | добавил order-2 в orders, размер 1: вызываю orderWaitQueue.signal()
[  51 мс] Packer-2   | взял order-2 из orders, размер 0: вызываю spaceWaitQueue.signal()
[  70 мс] Checkout-3 | добавил order-3 в orders, размер 1: вызываю orderWaitQueue.signal()
[  90 мс] Checkout-4 | добавил order-4 в orders, размер 2: вызываю orderWaitQueue.signal()
[ 112 мс] Checkout-5 | очередь orders заполнена, order-5 ждёт: вызываю spaceWaitQueue.await()
[ 334 мс] Packer-1   | упаковал order-1
[ 336 мс] Packer-1   | взял order-3 из orders, размер 1: вызываю spaceWaitQueue.signal()
[ 338 мс] Checkout-5 | добавил order-5 в orders, размер 2: вызываю orderWaitQueue.signal()
[ 353 мс] Packer-2   | упаковал order-2
[ 355 мс] Packer-2   | взял order-4 из orders, размер 1: вызываю spaceWaitQueue.signal()
[ 640 мс] Packer-1   | упаковал order-3
[ 640 мс] Packer-1   | взял order-5 из orders, размер 0: вызываю spaceWaitQueue.signal()
[ 658 мс] Packer-2   | упаковал order-4
[ 658 мс] Packer-2   | очередь orders пуста: вызываю orderWaitQueue.await()
[ 942 мс] Packer-1   | упаковал order-5
[ 942 мс] Packer-1   | очередь orders пуста: вызываю orderWaitQueue.await()
[ 943 мс] Packer-1   | ожидание следующего заказа прервано
[ 943 мс] Packer-2   | ожидание следующего заказа прервано
[ 943 мс] main       | все заказы упакованы
```

Миллисекунды у вас будут другими. Порядок событий для каждого заказа сохранится.

### Как это работает

#### Зачем Condition, если есть lock

`lock` защищает очередь `orders` от одновременного изменения. Однако `lock` не умеет ждать события «в очереди `orders` появился заказ».

Без **Condition** поток `Packer-1` мог бы держать `lock` и проверять `orders.isEmpty()` в цикле. Тогда поток `Checkout-1` не смог бы взять `lock` и добавить заказ, потому что `lock` держит поток `Packer-1`.

Метод `await` у поля `orderWaitQueue` решает эту проблему. Поток `Packer-1` вызывает `await` у этого поля, и метод `await` отпускает `lock`. После этого поток `Checkout-1` берёт `lock` и добавляет заказ.

#### Что await запоминает

Поток может взять `ReentrantLock` несколько раз подряд, например когда один метод под `lock` вызывает другой метод под тем же `lock`. Тогда **state** у `lock` больше 1.

Метод `await` запоминает значение **state** и отпускает `lock` целиком, то есть ставит **state** в 0. Когда поток после `signal` снова получает `lock`, метод `await` восстанавливает запомненное значение **state**.

Для **virtual thread** сон в `await` — это **park**. Поток снимается с **carrier thread**, и **carrier thread** выполняет другие **virtual thread**.

#### После signal поток ещё спит

Метод `signal` только переносит поток из очереди **Condition** в очередь `lock`. `lock` в этот момент держит поток, который вызвал `signal`.

Поэтому разбуженный поток выходит из `await` только после того, как поток, вызвавший `signal`, вызовет `unlock`.

Вызывать `await` и `signal` может только поток, который держит `lock`. Иначе метод бросает `IllegalMonitorStateException`.

#### Почему while, а не if

Поток, который вышел из `await`, проверяет условие ещё раз. Между `signal` и пробуждением другой поток мог взять `lock` раньше и забрать заказ из очереди `orders`.

Кроме того, документация `Condition` допускает пробуждение без `signal`. Цикл `while` после такого пробуждения снова отправляет поток в `await`.

#### Что видно в выводе

- В 28 мс оба потока, которые выполняют задачу класса `Packer`, спят в очереди поля `orderWaitQueue`, а `lock` свободен. Поэтому поток `Checkout-1` сразу берёт `lock` и добавляет `order-1`.
- В 112 мс очередь `orders` содержит `order-3` и `order-4`. Поток `Checkout-5` вызывает `await` у поля `spaceWaitQueue` и спит в очереди этого поля.
- В 336 мс поток `Packer-1` забирает `order-3` и вызывает `signal` у поля `spaceWaitQueue`. Поток `Checkout-5` получает `lock` после `unlock` и в 338 мс добавляет `order-5`.
- В конце метод `main` вызывает `interrupt()` у потоков `Packer-1` и `Packer-2`. Оба потока спят в `await` у поля `orderWaitQueue`, поэтому `await` бросает `InterruptedException`, и оба потока выходят из цикла.

### Рисунок

![Condition](images/lesson00-condition.png)

*Рис. 1. Потоки, которые выполняют задачу класса `Packer`, ждут заказ в очереди поля `orderWaitQueue`. Потоки, которые выполняют задачу класса `Checkout`, ждут место в очереди поля `spaceWaitQueue`. Метод `signal` переносит поток в очередь `lock`, и поток берёт `lock` после `unlock`.*

Каждая строка рисунка — один момент из вывода `PackingDemo`. Столбцы показывают заказы в очереди `orders`, владельца `lock` и три очереди потоков.

1. **Очередь `orders` пуста.** Потоки `Packer-1` и `Packer-2` по очереди взяли `lock`, увидели пустую очередь `orders` и вызвали `await` у поля `orderWaitQueue`. Метод `await` отпустил `lock`, поэтому владельца у `lock` нет. Оба потока, которые выполняют задачу класса `Packer`, спят в очереди поля `orderWaitQueue`.
2. **Checkout-1 добавил order-1.** Поток `Checkout-1` взял свободный `lock` и добавил `order-1` в очередь `orders`. Затем поток `Checkout-1` вызвал `signal` у поля `orderWaitQueue`. Метод `signal` перенёс поток `Packer-1` из очереди поля `orderWaitQueue` в очередь `lock`. Поток `Packer-1` ещё спит, потому что `lock` держит поток `Checkout-1`.
3. **Checkout-1 вызвал unlock.** `lock` освободился. Поток `Packer-1` проснулся, взял `lock`, вышел из `await` и забрал `order-1` из очереди `orders`. Поток `Packer-2` всё ещё спит в очереди поля `orderWaitQueue`.
4. **Очередь `orders` заполнена.** Очередь `orders` содержит `order-3` и `order-4`, а потоки `Packer-1` и `Packer-2` упаковывают `order-1` и `order-2` без `lock`. Поток `Checkout-5` взял `lock`, увидел заполненную очередь `orders` и вызвал `await` у поля `spaceWaitQueue`. Метод `await` отпустил `lock`, и поток `Checkout-5` спит в очереди поля `spaceWaitQueue`.
5. **Packer-1 взял order-3.** Поток `Packer-1` упаковал `order-1`, взял `lock` и забрал `order-3` из очереди `orders`. Затем поток `Packer-1` вызвал `signal` у поля `spaceWaitQueue`. Метод `signal` перенёс поток `Checkout-5` в очередь `lock`. После `unlock` поток `Checkout-5` возьмёт `lock` и добавит `order-5` на освободившееся место.

---

<a id="l0-offer"></a>

## return остатка: склад и счёт

Клиент хочет купить Ferrari или Jaguar. Перед списанием салон проверяет два условия.

На складе должна быть выбранная модель. На счёте клиента должно хватить денег, чтобы баланс не ушёл в минус.

Оба ожидания идут через **Condition**. Общие данные защищает `ReentrantLock`.

Класс [`CarShop`](../src/main/java/ru/interview/loom/reentrantlock/condition/CarShop.java) держит **lock** и два объекта **Condition**.

Поле `carInStock` — очередь потоков, которые ждут появления автомобиля на складе.

Поле `fundsOnAccount` — очередь потоков, которые ждут пополнения счёта.

Данные клиента читает внешняя система: отдельная база H2 в памяти, таблица `client`.

Склад лежит во второй базе H2 в памяти, таблица `warehouse`. Docker не нужен.

Метод `buy` после покупки возвращает остаток на счёте клиента. Это `return` после работы с **lock** и **Condition**.

Значение `return` вычисляется внутри `try`. Затем выполняется `finally` с `unlock`. Затем метод отдаёт остаток вызывающему коду.

```java

public long buy(long clientId, String model) throws InterruptedException {
    lock.lock();
    try {
        while (quantity(model) == 0) {
            carInStock.await();
        }

        long price = priceOf(model);

        while (balance(clientId) < price) {
            fundsOnAccount.await();
        }

        takeOne(model);
        long remaining = debit(clientId, price);
        return remaining;
    } finally {
        lock.unlock();
    }
}
```

Цикл `while` по складу отпускает **lock** через `await` у поля `carInStock`. Другой поток может вызвать `restock` и разбудить очередь через `signalAll`.

Цикл `while` по балансу отпускает **lock** через `await` у поля `fundsOnAccount`. Другой поток может вызвать `deposit` и разбудить очередь через `signalAll`.

Запуск — класс [`CarShopDemo`](../src/main/java/ru/interview/loom/reentrantlock/condition/CarShopDemo.java).

Анна хочет Ferrari. Ferrari на складе нет. Её поток ждёт на `carInStock`.

Борис хочет Jaguar. Jaguar на складе есть, но на счёте 10000 при цене 90000. Его поток ждёт на `fundsOnAccount`.

Потом салон кладёт Ferrari на склад. Анна покупает и получает остаток 20000.

Потом на счёт Бориса приходит 100000. Борис покупает Jaguar и получает остаток 20000.

Виртуальные потоки запускает `ExecutorService`: `Executors.newThreadPerTaskExecutor` и фабрика `Thread.ofVirtual()`.

```bash

cd /d/Project_infra/greeting-service-infra/loom-aggregator
./gradlew.bat -q carShopDemo
```


---
