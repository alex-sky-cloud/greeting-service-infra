# String pool, `intern()`, `StringBuilder` и `StringBuffer`

## 1. Тезисы

- **a)** Литерал `"abc"` компилятор записывает в constant pool class-файла. При первом выполнении кода с этим литералом JVM создаёт объект `String` и кладёт ссылку на него в string pool. Все одинаковые литералы дают один и тот же объект.
- **b)** `new String("abc")` создаёт новый объект в heap. Его поле `value` ссылается на тот же массив `byte[]`, что у литерала из pool, отдельный массив не создаётся. Сравнение с литералом через `==` даёт `false`, потому что объекты разные.
- **c)** `intern()` у строки, равной литералу, который уже есть в pool, возвращает ссылку на объект из pool. Память это не экономит: массив и так общий. Зато сравнение через `==` с литералом даёт `true`.
- **d)** Настоящий смысл `intern()` проявляется со строками, собранными во время выполнения (`StringBuilder`, конкатенация переменных, чтение из файла или сети). Если в pool нет равной строки, `intern()` добавит туда ссылку на эту строку.
- **e)** `StringBuilder.toString()` и `StringBuffer.toString()` возвращают новый объект `String` в heap с копией символов. С pool он не связан и без `intern()` туда не попадёт.
- **f)** Без `intern()` в heap может лежать сколько угодно одинаковых по содержимому строк, не связанных с pool. `equals()` для них даёт `true`, а `==` даёт `false`.

## 2. Пример кода

Запущен на JDK 21.

```java
public class Main {
    public static void main(String[] args) {
        // Строка собирается во время выполнения, в string pool её нет
        String built = new StringBuilder().append("a").append("bc").toString();

        // До intern(): это отдельный объект, не тот, что в pool
        System.out.println("built == \"abc\": " + (built == "abc"));

        // intern() возвращает ссылку на объект из pool
        String pooled = built.intern();
        System.out.println("pooled == \"abc\": " + (pooled == "abc"));
    }
}
```

Вывод:

```
built == "abc": false
pooled == "abc": true
```

## 3. Цитаты из официальной документации

### Неизменяемость строк

Источник: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/String.html

```
The String class represents character strings. All string literals in Java programs, such as "abc", are implemented as instances of this class.
Strings are constant; their values cannot be changed after they are created. String buffers support mutable strings. Because String objects are immutable they can be shared.
```

```
Класс String представляет символьные строки. Все строковые литералы в программах на Java, например "abc", реализованы как экземпляры этого класса. Строки константны: их значения нельзя изменить после создания. Изменяемые строки поддерживают string buffers. Поскольку объекты String неизменяемы, их можно использовать совместно.
```

### Метод `intern()` и string pool

Источник: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/String.html#intern()

```
Returns a canonical representation for the string object.
A pool of strings, initially empty, is maintained privately by the class String.
When the intern method is invoked, if the pool already contains a string equal to this String object as determined by the equals(Object) method, then the string from the pool is returned. Otherwise, this String object is added to the pool and a reference to this String object is returned.
It follows that for any two strings s and t, s.intern() == t.intern() is true if and only if s.equals(t) is true.
All literal strings and string-valued constant expressions are interned.
```

```
Метод возвращает каноническое представление объекта строки. Класс String сам хранит pool строк, который вначале пуст. Если при вызове intern в pool уже есть строка, равная этой по методу equals(Object), возвращается строка из pool. Иначе этот объект String добавляется в pool и возвращается ссылка на него. Отсюда следует, что для любых двух строк s и t выражение s.intern() == t.intern() истинно тогда и только тогда, когда s.equals(t) истинно. Все строковые литералы и строковые константные выражения интернируются.
```

### Строковые литералы в спецификации языка

Источник: https://docs.oracle.com/javase/specs/jls/se21/html/jls-3.html#jls-3.10.5

```
At run time, a string literal is a reference to an instance of class String (§4.3.3) that denotes the string represented by the string literal.
Moreover, a string literal always refers to the same instance of class String. This is because string literals - or, more generally, strings that are the values of constant expressions (§15.29) - are "interned" so as to share unique instances, as if by execution of the method String.intern (§12.5).
```

```
Во время выполнения строковый литерал — это ссылка на экземпляр класса String, который представляет строку этого литерала. Более того, строковый литерал всегда ссылается на один и тот же экземпляр класса String. Так происходит потому, что строковые литералы, а в общем случае и строки, являющиеся значениями константных выражений, интернируются, чтобы использовать общие уникальные экземпляры, как если бы для них вызывался метод String.intern.
```

### `StringBuilder.toString()`

Источник: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/StringBuilder.html#toString()

```
Returns a string representing the data in this sequence. A new String object is allocated and initialized to contain the character sequence currently represented by this object. This String is then returned. Subsequent changes to this sequence do not affect the contents of the String.
```

```
Метод возвращает строку с данными этой последовательности. Выделяется новый объект String, в который записывается текущая последовательность символов этого объекта, и затем эта String возвращается. Дальнейшие изменения последовательности не влияют на содержимое String.
```
