# Урок 6. `ThreadLocal` и `ScopedValue`

После урока вы сможете передавать данные запроса через цепочку вызовов без параметров. Вы также сможете объяснить, почему для **virtual threads** `ScopedValue` подходит лучше, чем `ThreadLocal`.

<a id="toc"></a>
## Оглавление

- [Теория](#lesson06-teoriya)
  - [Зачем нужен ThreadLocal](#lesson06-zachem-nuzhen-threadlocal)
  - [Своё значение в каждом потоке](#lesson06-svoe-znachenie-v-kazhdom-potoke)
  - [Почему ThreadLocal плохо масштабируется](#lesson06-pochemu-threadlocal-plokho-masshtabiruetsya)
  - [InheritableThreadLocal](#lesson06-inheritablethreadlocal)
  - [Что такое ScopedValue](#lesson06-chto-takoe-scopedvalue)
  - [Статус API](#lesson06-status-api)
  - [where, run и call](#lesson06-where-run-i-call)
  - [Вложенный binding](#lesson06-vlozhennyy-binding)
  - [Дочерний поток не видит binding](#lesson06-docherniy-potok-ne-vidit-binding)
  - [Что выбирать](#lesson06-chto-vybirat)
- [Выводы](#lesson06-vyvody)
- [Ссылки](#lesson06-ssylki)
- [Пример в тестах](#lesson06-primer-v-testakh)
- [Задание](#lesson06-zadanie)
  - [Ситуация](#lesson06-zadanie-situatsiya)
  - [Что нужно написать](#lesson06-zadanie-chto-napisat)
  - [Как проверить](#lesson06-zadanie-kak-proverit)
  - [Подсказка](#lesson06-zadanie-podskazka)

<a id="lesson06-teoriya"></a>
## Теория

<a id="lesson06-zachem-nuzhen-threadlocal"></a>
### Зачем нужен `ThreadLocal`

Иногда данные нужны глубоко в цепочке вызовов, а передавать их через параметры каждого метода неудобно. Такими данными бывают идентификатор запроса, текущий пользователь или транзакция. Для таких данных раньше использовали `ThreadLocal`.

Класс `ThreadLocal` объявлен в пакете `java.lang` и существует с Java 1.2. Javadoc описывает его так: «This class provides thread-local variables. These variables differ from their normal counterparts in that each thread that accesses one (via its get or set method) has its own, independently initialized copy of the variable».

- Метод `set(T value)` записывает значение для текущего потока.
- Метод `get()` читает значение текущего потока.
- Метод `remove()` удаляет значение текущего потока.

<a id="lesson06-svoe-znachenie-v-kazhdom-potoke"></a>
### Своё значение в каждом потоке

`ThreadLocal` работает и в **virtual threads**. У каждого потока своё значение, и значение одного потока другой поток не видит.

Причина видна в исходниках. Значения хранит не сам объект `ThreadLocal`, а поток.

- В классе `java.lang.Thread` есть поле `threadLocals` типа `ThreadLocal.ThreadLocalMap`.
- Метод `getMap(Thread t)` класса `ThreadLocal` берёт эту карту у текущего потока.
- Поэтому у каждого потока своя карта значений, в том числе у каждого **virtual thread**.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `get` в выражении `user.get()` и нажми `Ctrl+B`. IDEA откроет класс `ThreadLocal` из исходников JDK.

Пример записывает значение `main` в основном потоке и читает его из другого **virtual thread**.

```java
public static void main(String[] args) throws InterruptedException {
    ThreadLocal<String> user = new ThreadLocal<>();
    user.set("main");

    AtomicReference<String> seenInOtherThread = new AtomicReference<>();
    Thread other = Thread.ofVirtual().start(() -> seenInOtherThread.set(user.get()));
    other.join();

    System.out.println("значение в текущем потоке: " + user.get());
    System.out.println("значение в другом потоке:  " + seenInOtherThread.get());
}
```

Вывод:

```text
значение в текущем потоке: main
значение в другом потоке:  null
```

![У каждого потока своя копия ThreadLocal, при миллионе потоков копии занимают много памяти](images/lesson06-threadlocal-copies.png)

*У каждого **thread** своя копия значения `ThreadLocal`, и при миллионе **virtual threads** копии занимают много памяти.*

Итак, мы записали значение методом `set` класса `java.lang.ThreadLocal`. Другой поток получил `null`, потому что значения хранятся в поле `threadLocals` каждого потока отдельно.

<a id="lesson06-pochemu-threadlocal-plokho-masshtabiruetsya"></a>
### Почему `ThreadLocal` плохо масштабируется

С **virtual threads** у `ThreadLocal` есть неудобство.

- **virtual threads** не помещают в **thread pool**, и каждая задача получает новый поток.
- Поэтому значение в `ThreadLocal` живёт не дольше одной задачи.
- Кеширование дорогих объектов в `ThreadLocal` теряет смысл, потому что объект создаётся заново для каждой задачи.
- Потоков могут быть миллионы, и копии объектов займут много памяти.

Руководство Oracle советует заменять такие кеши неизменяемыми общими объектами.

<a id="lesson06-inheritablethreadlocal"></a>
### `InheritableThreadLocal`

Есть и другой вид `ThreadLocal`. Это класс `InheritableThreadLocal` из пакета `java.lang`. Он наследует `ThreadLocal` и существует с Java 1.2.

Javadoc описывает его так: «This class extends ThreadLocal to provide inheritance of values from parent thread to child thread: when a child thread is created, the child receives initial values for all inheritable thread-local variables for which the parent has values».

- Значение копируется из родителя в дочерний поток в момент создания дочернего потока.
- В исходниках копию делает метод `ThreadLocal.createInheritedMap`, который вызывается при создании объекта `Thread`.

Пример записывает значение `alice` в родителе и читает его в дочернем **virtual thread**.

```java
public static void main(String[] args) throws InterruptedException {
    InheritableThreadLocal<String> user = new InheritableThreadLocal<>();
    user.set("alice");

    AtomicReference<String> seenInChild = new AtomicReference<>();
    Thread child = Thread.ofVirtual().start(() -> seenInChild.set(user.get()));
    child.join();

    System.out.println("значение в дочернем потоке: " + seenInChild.get());
}
```

Вывод:

```text
значение в дочернем потоке: alice
```

Дочерний поток может отказаться от копирования. Для этого у **builder** есть метод `inheritInheritableThreadLocals(boolean inherit)` интерфейса **Thread.Builder**. Javadoc описывает его так: «Sets whether the thread inherits the initial values of inheritable-thread-local variables from the constructing thread. The default is to inherit».

Пример создаёт дочерний поток с параметром `false` и снова читает значение.

```java
public static void main(String[] args) throws InterruptedException {
    InheritableThreadLocal<String> user = new InheritableThreadLocal<>();
    user.set("alice");

    AtomicReference<String> seenInChild = new AtomicReference<>();
    Thread child = Thread.ofVirtual().inheritInheritableThreadLocals(false)
            .start(() -> seenInChild.set(user.get()));
    child.join();

    System.out.println("значение в дочернем потоке: " + seenInChild.get());
}
```

Вывод:

```text
значение в дочернем потоке: null
```

Итак, мы передали значение в дочерний поток через класс `InheritableThreadLocal` из пакета `java.lang`. Затем мы отключили копирование методом `inheritInheritableThreadLocals(false)` интерфейса **Thread.Builder**.

![InheritableThreadLocal копируется в дочерний virtual thread при его создании, поздняя смена значения в main thread дочернему не видна](images/lesson06-inheritable-copy.png)

*Дочерний **virtual thread** получает значение `InheritableThreadLocal` в момент создания. Если main thread позже сменит значение, дочерний **virtual thread** этого не увидит.*

<a id="lesson06-chto-takoe-scopedvalue"></a>
### Что такое `ScopedValue`

Теперь рассмотрим `ScopedValue`. Класс `ScopedValue` объявлен в пакете `java.lang`.

`ScopedValue` это значение, которое получает **binding** на время выполнения участка кода. **binding** это привязка объекта `ScopedValue` к конкретному значению в текущем потоке.

Javadoc описывает механизм так: «The ScopedValue API works by executing a method with a ScopedValue object bound to some value for the bounded period of execution of a method».

- Вне этого участка у `ScopedValue` значения нет.
- Значение внутри участка нельзя изменить.
- Новое значение можно дать только через новый **binding** во вложенном участке.

<a id="lesson06-status-api"></a>
### Статус API

Статус `ScopedValue` зависит от версии Java.

- В Java 21 `ScopedValue` был **preview API** и требовал флаг `--enable-preview`.
- В Java 25 его сделали стабильным по JEP 506. В исходниках JDK 27 у класса стоит пометка `@since 25`, а аннотации `@PreviewFeature` у него нет.
- В Java 27 флаг для `ScopedValue` не нужен.
- В тестах этого урока `ScopedValue` используется без флага.

<a id="lesson06-where-run-i-call"></a>
### `where`, `run` и `call`

Работа с `ScopedValue` состоит из трёх шагов.

- Объект создаёт статический метод `ScopedValue.newInstance()`. Javadoc описывает его так: «Creates a scoped value that is initially unbound for all threads».
- **binding** задаёт статический метод `ScopedValue.where(ScopedValue<T> key, T value)`. Метод возвращает объект класса `ScopedValue.Carrier`.
- Участок кода выполняют методы `run(Runnable op)` или `call(CallableOp op)` класса `ScopedValue.Carrier`.

Javadoc метода `run` описывает его так: «Runs an operation with each scoped value in this mapping bound to its value in the current thread». После завершения участка значение снимается: «When the operation completes (normally or with an exception), each scoped value in the mapping will revert to being unbound, or revert to its previous value when previously bound, in the current thread».

Читать значение помогают три метода класса `ScopedValue`.

- Метод `get()` возвращает значение внутри участка. Вне участка он бросает `NoSuchElementException`.
- Метод `isBound()` возвращает `true`, если **binding** есть в текущем потоке.
- Метод `orElse(T other)` возвращает значение, если **binding** есть, и `other`, если **binding** нет.

Посмотреть реализацию можно в IntelliJ IDEA. Поставь курсор на `where` и нажми `Ctrl+B`. IDEA откроет класс `ScopedValue` из исходников JDK. Вложенный класс `ScopedValue.Carrier` лежит в том же файле.

Пример проверяет `USER` вне участка, а затем читает значение внутри участка `run`.

```java
public static void main(String[] args) {
    List<String> seen = new ArrayList<>();

    System.out.println("isBound() вне участка: " + USER.isBound());
    System.out.println("orElse вне участка: " + USER.orElse("anonymous"));
    try {
        USER.get();
    } catch (NoSuchElementException error) {
        System.out.println("get() вне участка: " + error.getClass().getSimpleName());
    }

    ScopedValue.where(USER, "alice").run(() -> seen.add(USER.get()));

    System.out.println("внутри участка: " + seen);
    System.out.println("isBound() после участка: " + USER.isBound());
}

private static final ScopedValue<String> USER = ScopedValue.newInstance();
```

Вывод:

```text
isBound() вне участка: false
orElse вне участка: anonymous
get() вне участка: NoSuchElementException
внутри участка: [alice]
isBound() после участка: false
```

![Значение ScopedValue видно только внутри участка where и run, вне участка binding нет](images/lesson06-scopedvalue-scope.png)

*Значение `ScopedValue` видно только внутри участка `where` и `run`.*

Метод `call` отличается от `run` тем, что возвращает результат участка. Он принимает функциональный интерфейс `ScopedValue.CallableOp`, который может бросать проверяемое исключение. Javadoc метода `call` говорит: «If op completes with an exception then it propagated by this method».

Пример возвращает из участка имя пользователя в верхнем регистре.

```java
public static void main(String[] args) {
    String result = ScopedValue.where(USER, "alice").call(() -> USER.get().toUpperCase());

    System.out.println("результат call: " + result);
}

private static final ScopedValue<String> USER = ScopedValue.newInstance();
```

Вывод:

```text
результат call: ALICE
```

Итак, мы создали **binding** методом `ScopedValue.where`, а участок выполнили методами `run` и `call` класса `ScopedValue.Carrier`. Значение мы читали методами `get()`, `isBound()` и `orElse` класса `ScopedValue`.

<a id="lesson06-vlozhennyy-binding"></a>
### Вложенный **binding**

**bindings** можно вкладывать друг в друга. Внутренний **binding** закрывает внешний только до выхода из внутреннего участка. После выхода из внутреннего участка внешнее значение возвращается.

Это поведение описывает уже приведённая цитата из Javadoc метода `run`: значение «will revert to being unbound, or revert to its previous value when previously bound».

Пример задаёт `alice` во внешнем участке и `bob` во внутреннем участке.

```java
public static void main(String[] args) {
    List<String> seen = new ArrayList<>();
    ScopedValue.where(USER, "alice").run(() -> {
        seen.add(USER.get());
        ScopedValue.where(USER, "bob").run(() -> seen.add(USER.get()));
        seen.add(USER.get());
    });

    System.out.println("значения по порядку: " + seen);
}

private static final ScopedValue<String> USER = ScopedValue.newInstance();
```

Вывод:

```text
значения по порядку: [alice, bob, alice]
```

Итак, мы вложили один вызов `ScopedValue.where(...).run(...)` в другой. После выхода из внутреннего участка `get()` снова вернул `alice`.

![Вложенный where(USER, "bob").run временно перекрывает binding alice, после выхода снова виден alice, вне всех участков binding нет](images/lesson06-nested-binding.png)

*Вложенный `where` временно перекрывает **binding**: внутри него `USER.get()` возвращает `bob`. После выхода из вложенного `run` снова виден `alice`, а вне всех участков **binding** нет.*

<a id="lesson06-docherniy-potok-ne-vidit-binding"></a>
### Дочерний поток не видит **binding**

**binding** живёт в том потоке, который его создал. Обычный дочерний поток этот **binding** не видит. Javadoc метода `isBound()` подчёркивает это словами «if this scoped value is bound in the current thread».

Пример создаёт **binding** и внутри участка запускает дочерний **virtual thread**.

```java
public static void main(String[] args) throws Exception {
    AtomicBoolean boundInChild = new AtomicBoolean();
    ScopedValue.where(USER, "alice").run(() -> {
        Thread child = Thread.ofVirtual().start(() -> boundInChild.set(USER.isBound()));
        try {
            child.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    });

    // Привязка живёт в потоке, который её создал. Другой поток её не видит
    System.out.println("дочерний поток видит binding: " + boundInChild.get());
}

private static final ScopedValue<String> USER = ScopedValue.newInstance();
```

Вывод:

```text
дочерний поток видит binding: false
```

![Обычный дочерний поток не видит binding ScopedValue владельца](images/lesson06-scopedvalue-not-inherited.png)

*Обычный дочерний **virtual thread** **binding** у `ScopedValue` не видит.*

**subtasks** в `StructuredTaskScope` ведут себя иначе. Они наследуют **bindings** владельца **scope**. Это покажет урок 8.

Итак, мы проверили методом `isBound()` класса `ScopedValue`, что дочерний поток из `Thread.ofVirtual().start(...)` **binding** не видит.

<a id="lesson06-chto-vybirat"></a>
### Что выбирать

Выбор простой. Для новых данных запроса берите `ScopedValue`.

Javadoc класса `ScopedValue` объясняет причину: «A ScopedValue should be preferred over a ThreadLocal for cases where the goal is "one-way transmission" of data without using method parameters». Там же названы три проблемы `ThreadLocal`.

- Любой вызываемый метод может записать в `ThreadLocal` новое значение.
- Значение в `ThreadLocal` живёт без ограничения, пока его не удалят методом `remove()`.
- Наследование через `InheritableThreadLocal` дорогое, потому что карту значений копируют при создании каждого дочернего потока.

`ThreadLocal` остаётся рабочим и не объявлен устаревшим. Но он ведёт себя хуже, когда потоков очень много.

В проекте loom-aggregator эта тема стоит в задании 5 из файла `TASKS.md`. Там идентификатор запроса получает **binding** через `ScopedValue` в классе `RequestContext` и уходит в заголовок `X-Request-Id`.

[↑ К оглавлению](#toc)

<a id="lesson06-vyvody"></a>
## Выводы

- `ThreadLocal` хранит отдельное значение в каждом потоке, в том числе в **virtual thread**. Значения лежат в поле `threadLocals` класса `Thread`.
- **virtual threads** не помещают в **thread pool**, поэтому кеш в `ThreadLocal` живёт не дольше задачи и плохо масштабируется.
- `InheritableThreadLocal` копирует значение в дочерний поток при его создании. Отключить копирование можно методом `inheritInheritableThreadLocals(false)`.
- `ScopedValue` даёт **binding** только на время участка `run` или `call`. Вне участка значения нет.
- Вложенный **binding** временно закрывает внешний, а обычный дочерний поток **binding** не видит.
- Для новых данных запроса берите `ScopedValue`. `ThreadLocal` остаётся рабочим, но при большом числе потоков ведёт себя хуже.

[↑ К оглавлению](#toc)

<a id="lesson06-ssylki"></a>
## Ссылки

- [JEP 506, Scoped Values, Java 25](https://openjdk.org/jeps/506)
- [Javadoc класса ScopedValue](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/ScopedValue.html)
- [Javadoc класса ThreadLocal](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/ThreadLocal.html)
- [Руководство Oracle, раздел об адаптации и ThreadLocal](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

[↑ К оглавлению](#toc)

<a id="lesson06-primer-v-testakh"></a>
## Пример в тестах

Примеры этого урока лежат в классе `Lesson06ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson06/examples/Lesson06ExamplesTest.java`.

Тесты идут в том же порядке, что и разделы теории. Это `threadLocalKeepsSeparateValueInEveryThread`, `inheritableThreadLocalIsCopiedIntoChildAtStart`, `childCanRefuseToInheritThreadLocals`, `scopedValueIsBoundOnlyInsideRun`, `callReturnsResultOfAction`, `nestedBindingHidesOuterValueOnlyInsideInnerScope` и `plainChildThreadDoesNotSeeScopedValue`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson06.examples.Lesson06ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса.

[↑ К оглавлению](#toc)

<a id="lesson06-zadanie"></a>
## Задание

<a id="lesson06-zadanie-situatsiya"></a>
### Ситуация

Урок 6 показал, как передавать данные запроса без `ThreadLocal`. Для этого используют `ScopedValue`.

- Значение получает **binding** на время вызова.
- Внутри вызова значение видно.
- Во вложенном **binding** значение временно заменяется.
- После выхода из вложенного **binding** возвращается прежнее значение.

В задании данными запроса служит имя текущего пользователя. Вы пишете класс `UserContext`, который хранит это имя в `ScopedValue`. К нему вы добавляете два класса.

- Первый класс проверяет вложенные **bindings**.
- Второй класс проверяет, что каждый **virtual thread** видит своего пользователя.

<a id="lesson06-zadanie-chto-napisat"></a>
### Что нужно написать

Заготовка класса это файл, в котором уже есть имена методов и их параметры. Тело каждого метода бросает `UnsupportedOperationException("TODO")`. Замените эту строку своим кодом. Имена классов, методов и параметров менять нельзя, потому что по ним тест находит ваш код.

Нужно доработать три класса. Все три класса лежат в папке `src/main/java/ru/interview/loom/lessons/lesson06/`. Пакет у всех классов `ru.interview.loom.lessons.lesson06`. Начните с `UserContext`, потому что два других класса работают с ним.

Класс `UserContext` хранит текущего пользователя. В классе должно быть поле типа `ScopedValue<String>`. Поле типа `ThreadLocal` использовать нельзя. В классе два метода.

- `public <T> T callAs(String userId, Callable<T> action) throws Exception` создаёт **binding** значения `userId` и выполняет `action`. Метод возвращает результат `action`. Исключение из `action` выходит из метода без обёртки.
- `public String currentUser()` возвращает текущего пользователя. Если **binding** нет, метод возвращает строку `anonymous`.

Класс `NestedUserBindings` проверяет вложенные **bindings**. Конструктор `NestedUserBindings(UserContext context)` в заготовке уже есть. Метод `public List<String> nestedBindings(String outerUser, String innerUser) throws Exception` возвращает список из трёх значений.

- Первое значение читается во внешнем **binding** для `outerUser`.
- Второе значение читается во вложенном **binding** для `innerUser`.
- Третье значение читается снова во внешнем **binding**, после выхода из вложенного.

Метод должен работать через переданный `context`, а не через свой `ScopedValue`.

Класс `VirtualThreadUserProbe` проверяет **virtual threads**. Конструктор `VirtualThreadUserProbe(UserContext context)` в заготовке уже есть. Метод `public List<String> usersSeenByVirtualThreads(List<String> userIds) throws InterruptedException` запускает по одному **virtual thread** на каждый идентификатор.

- Каждый поток вызывает `currentUser()` внутри `callAs` со своим идентификатором.
- Метод возвращает то, что увидел каждый поток, в порядке идентификаторов.

Другие классы и тесты менять не нужно.

<a id="lesson06-zadanie-kak-proverit"></a>
### Как проверить

Тесты находятся в трёх классах. Все три класса лежат в папке `src/test/java/ru/interview/loom/lessons/lesson06/`.

- `Lesson06ExerciseTest` проверяет `UserContext`.
  - Вне **binding** метод `currentUser()` возвращает `anonymous`.
  - Внутри `callAs("alice", ...)` действие видит `alice` и возвращает свой результат. После выхода `currentUser()` снова возвращает `anonymous`.
  - Исключение `IOException` из действия доходит до вызывающего кода.
  - Кроме поведения, тест через рефлексию смотрит, что в классе есть поле `ScopedValue` и нет поля `ThreadLocal`.
- `Lesson06NestedBindingsExerciseTest` проверяет `NestedUserBindings`. Для `alice` и `bob` метод должен вернуть `alice`, `bob`, `alice` в таком порядке.
- `Lesson06VirtualThreadsExerciseTest` проверяет `VirtualThreadUserProbe`. Тест передаёт сто идентификаторов от `user-0` до `user-99`. Метод должен вернуть те же сто значений в том же порядке.

Пока заготовки не написаны, тесты падают. Это нормально.

Запуск всех тестов задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson06.*ExerciseTest"
```

Запуск одного теста задания.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson06.Lesson06ExerciseTest"
```

В IntelliJ IDEA откройте нужный класс теста и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все шесть тестов зелёные.

<a id="lesson06-zadanie-podskazka"></a>
### Подсказка

Нужные приёмы показаны в теории этого урока. Смотрите разделы «`where`, `run` и `call`» и «Вложенный **binding**».

Вне **binding** метод `get()` бросает исключение. Чтобы вернуть `anonymous`, проверьте наличие **binding** методом `isBound()` или используйте `orElse`.

Каждый поток из `VirtualThreadUserProbe` должен записать свой ответ в то место списка, которое соответствует его идентификатору. Тогда порядок результатов не зависит от того, какой поток закончил работу первым.

[↑ К оглавлению](#toc)
