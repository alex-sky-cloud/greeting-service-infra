# String, StringBuilder и StringBuffer

Документ разбирает, что на собеседовании senior путают: `StringBuffer` **thread-safe**, но пара вызовов `append()` не атомарна. Это другая поломка, чем гонка в `StringBuilder`.

`String` символы не меняет. `StringBuilder` и `StringBuffer` меняют внутренний массив. Разница только в `synchronized` на методах `StringBuffer`.

## Что спрашивают

Типичный вопрос совпадает с пунктом 3 основного файла: почему `String` неизменяем, что такое **String Pool**, чем `==` отличается от `equals()`, почему `+` в цикле собирают через `StringBuilder`.

Дальше senior обычно просят сравнить три класса и назвать поломку при общем буфере.

1. Почему `String` можно передавать между **thread** без lock.
2. Чем `StringBuilder` отличается от `StringBuffer`.
3. Что ломается, если два **thread** вызывают `append()` на одном `StringBuilder`.
4. Почему `StringBuffer` не спасает пару `append("Hello")` и `append(" World")` без внешнего `synchronized`.

## String

После создания объекта `String` его символы изменить нельзя. Методы вроде `toUpperCase()` или `concat()` возвращают новый объект `String`.

```java

String city = "pune";
String upper = city.toUpperCase(); // "PUNE"
// city всё ещё "pune"
```

Источник: https://docs.oracle.com/en/java/javase/26/docs/api/java.base/java/lang/String.html

**Цитата:**

> Strings are constant; their values cannot be changed after they are created. String buffers support mutable strings. Because String objects are immutable they can be shared.

**Перевод:**

> Строки постоянны: их содержимое нельзя изменить после создания. Изменяемые строки дают string buffer. Объекты `String` можно разделять, потому что они неизменяемы.

Несколько **thread** читают один объект `String` без `synchronized`. Ни один **thread** не может подменить символы другому.

Ссылка на поле типа `String` всё равно должна стать видимой по правилам JMM: литерал в `static final` поле виден сам, а результат `new String(...)`, записанный в обычное поле, публикуют через `volatile`, `synchronized` или безопасную публикацию объекта-владельца.

## StringBuilder: гонка внутри одного вызова

`StringBuilder` меняет массив `value` (`byte[]`) и поле `count` (`int`, число записанных символов) без `synchronized`.

Источник: https://docs.oracle.com/en/java/javase/26/docs/api/java.base/java/lang/StringBuilder.html

**Цитата:**

> Instances of `StringBuilder` are not safe for use by multiple threads. If such synchronization is required then it is recommended that `StringBuffer` be used.

**Перевод:**

> Экземпляры `StringBuilder` небезопасны для нескольких **thread**. Если синхронизация нужна, берут `StringBuffer`.

Метод `append(String)` в `AbstractStringBuilder` (JDK 17) делает три шага без lock:

```java

// длина вставляемой строки, например 2 для "AB"
int len = str.length();
// при необходимости увеличить массив value
ensureCapacityInternal(count + len);
// записать символы начиная с текущего count
putStringAt(count, str);
// сдвинуть длину буфера на len
count += len;
```

Два **thread** читают одно и то же `count`, пишут в одни ячейки массива и оба делают `count += len`.

Что получается:

- символы одного `append()` затирают символы другого;
- `length()` больше, чем реально записанных символов, или наоборот;
- при гонке во время роста массива возможен `ArrayIndexOutOfBoundsException`.

Это повреждение внутреннего состояния. Буфер после гонки нельзя считать строкой.

![StringBuilder: гонка за count и массивом](images/stringbuilder-race.png)

По шагам на схеме:

1. **Thread** A читает `count = 0` и пишет `"AB"` в ячейки `0` и `1`.
2. **Thread** B тоже читает `count = 0` и пишет `"CD"` в те же ячейки. Вставка `"AB"` потеряна.
3. Оба **thread** увеличивают `count`. `length()` становится `4`, хотя в массиве лежит `"CD"` и мусор.

`StringBuilder` собирают в одном **thread**. Так делают локальную переменную в цикле.

## StringBuffer: один метод цел, пара методов — нет

`StringBuffer` **thread-safe**. Методы помечены `synchronized`. Один вызов `append("Hello")` целиком записывает символы и обновляет `count`. После возврата из метода буфер согласован: `length()` равен числу записанных символов, символы этого вызова не рвутся.

Источник: https://docs.oracle.com/en/java/javase/26/docs/api/java.base/java/lang/StringBuffer.html

**Цитата:**

> A thread-safe, mutable sequence of characters.
>
> String buffers are safe for use by multiple threads. The methods are synchronized where necessary so that all the operations on any particular instance behave as if they occur in some serial order that is consistent with the order of the method calls made by each of the individual threads involved.

**Перевод:**

> Потокобезопасная изменяемая последовательность символов.
>
> Буферы безопасны для нескольких **thread**. Методы синхронизированы там, где нужно, чтобы операции над одним экземпляром шли в некотором последовательном порядке, согласованном с порядком вызовов каждого участвующего **thread**.

Неверно говорить, что `StringBuffer` «тоже не потокобезопасный, потому что между двумя `append()` вклинивается другой **thread**». Вклинивание есть. Поломка другая.

```java

StringBuffer buffer = new StringBuffer();

// Thread A
buffer.append("Hello");
buffer.append(" World");

// Thread B
buffer.append("X");
```

Каждый `append()` берёт lock на `buffer`, пишет свой фрагмент целиком и отпускает lock. Между `append("Hello")` и `append(" World")` **thread** B успевает вызвать свой `append("X")`.

Результат, например `HelloX World`. Длина всегда сумма длин всех завершённых вызовов. Символы `"Hello"` не превращаются в `"HelXlo"`. Это перемешанный порядок целых фрагментов, а не порванный массив.

![StringBuffer: между двумя append вклинивается чужой](images/stringbuffer-interleave.png)

По шагам на схеме:

1. **Thread** A записывает `"Hello"`. Буфер согласован, `length()` равен `5`.
2. **Thread** B записывает `"X"`. Буфер `HelloX`, `length()` равен `6`.
3. **Thread** A записывает `" World"`. Буфер `HelloX World`, `length()` равен `12`. Пара `Hello` + ` World` не стоит рядом.

Чтобы пара вызовов шла подряд, оба вызывают внутри одного `synchronized (buffer)`.

```java

synchronized (buffer) {
    buffer.append("Hello");
    buffer.append(" World");
}
```

`StringBuffer` синхронизирует только приёмник, не источник. Если в `append(source)` передать общий изменяемый `CharSequence`, вызывающий код сам держит источник неизменным на время вызова.

Источник: https://docs.oracle.com/en/java/javase/26/docs/api/java.base/java/lang/StringBuffer.html

**Цитата:**

> Whenever an operation occurs involving a source sequence (such as appending or inserting from a source sequence), this class synchronizes only on the string buffer performing the operation, not on the source.

**Перевод:**

> При операции с исходной последовательностью, например `append` или `insert` из другого буфера, класс берёт lock только на свой буфер, не на источник.

## Чем ответы отличаются

`StringBuilder`, два **thread**, один объект:

- гонка за `count` и массивом внутри одного `append()`;
- потерянные символы, неверная длина, exception;
- внутреннее состояние повреждено.

`StringBuffer`, два **thread**, один объект:

- каждый `append()` цел, длина после каждого вызова верная;
- между двумя вызовами одного **thread** вклинивается целый `append()` другого;
- тексты перемешаны фрагментами, массив не порван.

`StringBuffer` не делают «ещё одним непотокобезопасным билдером». Его берут, когда один буфер правда делят. Локальную сборку в цикле делают через `StringBuilder`: lock на каждом `append()` ничего не защищает и только тормозит.
