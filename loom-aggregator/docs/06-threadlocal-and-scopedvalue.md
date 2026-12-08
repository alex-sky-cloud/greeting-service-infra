# Урок 6. `ThreadLocal` и `ScopedValue`

После урока вы сможете передавать данные запроса через вызовы без параметров и объясните, чем `ScopedValue` лучше `ThreadLocal` для **virtual threads**.

## Теория

### Зачем нужен `ThreadLocal`

Иногда данные нужны глубоко в цепочке вызовов, а передавать их параметрами неудобно. Это идентификатор запроса, пользователь или транзакция. Для таких данных раньше использовали `ThreadLocal`.

### Своё значение в каждом потоке

`ThreadLocal` работает и в **virtual threads**. У каждого потока своё значение. Значение одного потока другой поток не видит.

```java
ThreadLocal<String> user = new ThreadLocal<>();
user.set("main");

Thread other = Thread.ofVirtual().start(() -> seenInOtherThread.set(user.get()));
other.join();

assertThat(user.get()).isEqualTo("main");
assertThat(seenInOtherThread.get()).isNull();
```

![У каждого потока своя копия ThreadLocal, при миллионе потоков копии занимают много памяти](images/lesson06-threadlocal-copies.png)

*У каждого потока своя копия, и при миллионе потоков копии занимают много памяти.*

### Почему `ThreadLocal` плохо масштабируется

Есть неудобство.

- **virtual threads** не помещают в **thread pool**, и каждая задача получает новый поток.
- Поэтому значение в `ThreadLocal` не переживает задачу.
- Кеширование дорогих объектов в `ThreadLocal` теряет смысл, ведь объект создаётся заново для каждой задачи.
- Потоков могут быть миллионы, и копии объектов займут много памяти.

Руководство Oracle советует заменять такие кеши неизменяемыми общими объектами.

### `InheritableThreadLocal`

Есть и другой вид, `InheritableThreadLocal`. Он копирует значение родителя в дочерний поток в момент создания потока.

```java
InheritableThreadLocal<String> user = new InheritableThreadLocal<>();
user.set("alice");

Thread child = Thread.ofVirtual().start(() -> seenInChild.set(user.get()));
child.join();

assertThat(seenInChild.get()).isEqualTo("alice");
```

Дочерний поток может отказаться от копирования. Для этого у **builder** есть метод `inheritInheritableThreadLocals`.

```java
Thread child = Thread.ofVirtual().inheritInheritableThreadLocals(false)
        .start(() -> seenInChild.set(user.get()));
child.join();

assertThat(seenInChild.get()).isNull();
```

### Что такое `ScopedValue`

Теперь о `ScopedValue`. Это значение, которое получает **binding** на время выполнения участка кода. Вне этого участка значения нет. Его нельзя изменить, а можно только создать новый **binding** во вложенном участке.

### Статус API

Статус зависит от версии.

- В Java 21 `ScopedValue` был **preview API** и требовал флаг `--enable-preview`.
- В Java 25 его сделали стабильным по JEP 506.
- В Java 27 никакой флаг для него не нужен.
- В тестах этого урока `ScopedValue` используется без флага.

### `where`, `run` и `call`

**binding** делается методом `where`, а выполнение методами `run` или `call`. Внутри участка значение читается через `get()`. Вне участка `isBound()` возвращает `false`, а `get()` бросает `NoSuchElementException`.

```java
private static final ScopedValue<String> USER = ScopedValue.newInstance();
...
assertThat(USER.isBound()).isFalse();
assertThat(USER.orElse("anonymous")).isEqualTo("anonymous");
assertThatThrownBy(USER::get).isInstanceOf(NoSuchElementException.class);

ScopedValue.where(USER, "alice").run(() -> seen.add(USER.get()));

assertThat(seen).containsExactly("alice");
assertThat(USER.isBound()).isFalse();
```

![Значение ScopedValue видно только внутри участка where и run, вне участка binding нет](images/lesson06-scopedvalue-scope.png)

*Значение `ScopedValue` видно только внутри участка `where` и `run`.*

Метод `call` возвращает результат участка.

```java
String result = ScopedValue.where(USER, "alice").call(() -> USER.get().toUpperCase());

assertThat(result).isEqualTo("ALICE");
```

### Вложенный **binding**

**bindings** вкладываются друг в друга. Внутренний **binding** закрывает внешний только до выхода из внутреннего участка. После выхода внешнее значение возвращается.

```java
ScopedValue.where(USER, "alice").run(() -> {
    seen.add(USER.get());
    ScopedValue.where(USER, "bob").run(() -> seen.add(USER.get()));
    seen.add(USER.get());
});

assertThat(seen).containsExactly("alice", "bob", "alice");
```

### Дочерний поток не видит **binding**

**binding** живёт в том потоке, который его создал. Обычный дочерний поток его не видит.

```java
ScopedValue.where(USER, "alice").run(() -> {
    Thread child = Thread.ofVirtual().start(() -> boundInChild.set(USER.isBound()));
    ...
});

// Привязка живёт в потоке, который её создал. Другой поток её не видит
assertThat(boundInChild.get()).isFalse();
```

![Обычный дочерний поток не видит binding ScopedValue владельца](images/lesson06-scopedvalue-not-inherited.png)

*Обычный дочерний поток **binding** у `ScopedValue` не видит.*

**subtasks** в `StructuredTaskScope` ведут себя иначе. Они наследуют **bindings** владельца **scope**. Это покажет урок 8.

### Что выбирать

Выбор простой. Для новых данных запроса берите `ScopedValue`. `ThreadLocal` остаётся рабочим и не объявлен устаревшим. Но он ведёт себя хуже, когда потоков очень много.

В проекте loom-aggregator эта тема стоит в задании 5 из файла `TASKS.md`. Там идентификатор запроса получает **binding** через `ScopedValue` в классе `RequestContext` и уходит в заголовок `X-Request-Id`.

## Выводы

- `ThreadLocal` хранит отдельное значение в каждом потоке, в том числе в **virtual thread**.
- **virtual threads** не помещают в **thread pool**, поэтому кеш в `ThreadLocal` не переживает задачу и плохо масштабируется.
- `ScopedValue` даёт **binding** только на время участка `run` или `call`. Вне участка значения нет.
- Вложенный **binding** временно закрывает внешний, а обычный дочерний поток **binding** не видит.
- Для новых данных запроса берите `ScopedValue`. `ThreadLocal` остаётся рабочим, но при большом числе потоков ведёт себя хуже.

## Ссылки

- [JEP 506, Scoped Values, Java 25](https://openjdk.org/jeps/506)
- [Javadoc класса ScopedValue](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/ScopedValue.html)
- [Javadoc класса ThreadLocal](https://docs.oracle.com/en/java/javase/27/docs/api/java.base/java/lang/ThreadLocal.html)
- [Руководство Oracle, раздел об адаптации и ThreadLocal](https://docs.oracle.com/en/java/javase/27/core/virtual-threads.html)

## Пример в тестах

Примеры лежат в классе `Lesson06ExamplesTest`. Путь к нему `src/test/java/ru/interview/loom/lessons/lesson06/examples/Lesson06ExamplesTest.java`.

Тесты идут в порядке теории. Это `threadLocalKeepsSeparateValueInEveryThread`, `inheritableThreadLocalIsCopiedIntoChildAtStart`, `childCanRefuseToInheritThreadLocals`, `scopedValueIsBoundOnlyInsideRun`, `callReturnsResultOfAction`, `nestedBindingHidesOuterValueOnlyInsideInnerScope` и `plainChildThreadDoesNotSeeScopedValue`.

Запуск примеров в командной строке Windows.

```bat
gradlew.bat test --tests "ru.interview.loom.lessons.lesson06.examples.Lesson06ExamplesTest"
```

В IntelliJ IDEA откройте файл класса и нажмите зелёную кнопку рядом с названием класса.

## Задание

Нужно написать класс `UserContext`. Заготовка лежит в `src/main/java/ru/interview/loom/lessons/lesson06/UserContext.java`.

В классе должно быть поле `ScopedValue<String>`. Поле `ThreadLocal` использовать нельзя.

Метод `callAs` создаёт **binding** идентификатора пользователя и выполняет переданное действие. Он возвращает результат действия. Исключение действия он пробрасывает вызывающему.

Метод `currentUser` возвращает текущего пользователя. Если **binding** нет, он возвращает строку `anonymous`.

Метод `nestedBindings` возвращает список из трёх значений. Первое значение читается во внешнем **binding**. Второе значение читается во вложенном **binding**. Третье значение читается снова во внешнем **binding** после выхода из вложенного.

Метод `usersSeenByVirtualThreads` запускает по **virtual thread** на каждый идентификатор. Каждый поток выполняет `currentUser()` внутри `callAs` со своим идентификатором. Метод возвращает результаты в порядке идентификаторов.

Тест задания называется `Lesson06ExerciseTest`. Он лежит в `src/test/java/ru/interview/loom/lessons/lesson06/Lesson06ExerciseTest.java`. Кроме поведения, он смотрит через рефлексию, что в классе есть поле `ScopedValue` и нет `ThreadLocal`.

Запуск теста задания в командной строке Windows.

```bat
gradlew.bat exerciseTest --tests "ru.interview.loom.lessons.lesson06.Lesson06ExerciseTest"
```

В IntelliJ IDEA откройте `Lesson06ExerciseTest` и нажмите зелёную кнопку рядом с названием класса. Тест запустится через Gradle.

Задание принято, когда все шесть тестов зелёные.
