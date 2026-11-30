## Что делает конструктор

```java
char[] password = passwordField.getPassword();

PBEKeySpec spec = new PBEKeySpec(password);
```

Конструктор принимает твой массив `password` и **создаёт внутри объекта свою собственную копию** этого массива.

То есть после этой строки:

- `password` — твой исходный массив, полученный из `JPasswordField`;
- внутри `spec` — ещё один отдельный массив с теми же символами.

`clearPassword()` затирает **именно внутреннюю копию внутри `spec`**, а не твой исходный `password`. Документация прямо называет это «internal copy of the password».[^11_1][^11_2]

## Что возвращает getPassword()

```java
char[] copy = spec.getPassword();
```

`getPassword()` возвращает **ещё одну копию** пароля из внутреннего массива `spec`. Это не ссылка на внутренний массив, а новый `char[]`.

Поэтому после `clearPassword()`:

- внутренняя копия в `spec` очищена;
- но `copy`, если ты его уже получил, всё ещё содержит пароль;
- и твой исходный `password` тоже всё ещё содержит пароль.

Документация отдельно предупреждает: `getPassword()` возвращает копию, и **очистить её должен вызывающий код**.[^11_2][^11_1]

## Что именно нужно очищать

Если ты сделал так:

```java
char[] password = passwordField.getPassword();
PBEKeySpec spec = new PBEKeySpec(password);
```

то нужно очистить **два** массива:

```java
spec.clearPassword();          // очищает копию внутри PBEKeySpec
Arrays.fill(password, '\0');   // очищает твой исходный массив
```

Если ты ещё вызвал `getPassword()`:

```java
char[] copy = spec.getPassword();
```

то нужно очистить **три** массива:

```java
spec.clearPassword();
Arrays.fill(password, '\0');
Arrays.fill(copy, '\0');
```


## Почему так сделано

`PBEKeySpec` не может безопасно очистить твой исходный массив, потому что он не знает, нужен ли он тебе ещё. Например, ты мог передать один и тот же `char[]` в несколько `KeySpec` или использовать его для другой проверки. Поэтому API разделяет ответственность:

- `PBEKeySpec` отвечает за **свою внутреннюю копию**;
- ты отвечаешь за **свой исходный массив**;
- ты отвечаешь за **копии, полученные через `getPassword()`**.[^11_1][^11_2]


## Правильный вариант

```java
char[] password = passwordField.getPassword();
PBEKeySpec spec = null;

try {
    spec = new PBEKeySpec(password, salt, iterations, keyLength);

    SecretKeyFactory factory =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");

    SecretKey key = factory.generateSecret(spec);

    // работа с ключом

} finally {
    if (spec != null) {
        spec.clearPassword();       // очищает внутреннюю копию PBEKeySpec
    }

    Arrays.fill(password, '\0');    // очищает исходный массив из JPasswordField
    passwordField.setText("");      // очищает поле ввода
}
```

Итого: **`clearPassword()` не затирает тот `char[]`, который ты передал в конструктор. Он затирает внутреннюю копию, созданную `PBEKeySpec`. А `getPassword()` возвращает ещё одну отдельную копию, которую тоже нужно затирать самому.**[^11_2][^11_1]

<span style="display:none">[^11_10][^11_11][^11_12][^11_13][^11_14][^11_15][^11_3][^11_4][^11_5][^11_6][^11_7][^11_8][^11_9]</span>

<div align="center">⁂</div>

[^11_1]: https://docs.oracle.com/en/java/javase/18/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_2]: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_3]: http://docs.oracle.com/javase/9/docs/api/javax/crypto/spec/PBEKeySpec.html

[^11_4]: https://docs.oracle.com/en/java/javase//20/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_5]: https://docs.oracle.com/en/java/javase/25/docs/api/java.base////javax/crypto/spec/PBEKeySpec.html

[^11_6]: https://docs.oracle.com/en/java/javase/19/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_7]: https://docs.oracle.com/en/java/javase/27/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_8]: https://docs.oracle.com/en/java/javase/26/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_9]: https://docs.oracle.com/en/java/javase/23/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_10]: https://docs.oracle.com/javase/8/docs/api/javax/crypto/spec/PBEKeySpec.html

[^11_11]: https://docs.oracle.com/en/java/javase/11/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_12]: https://docs.oracle.com/en/java/javase/22/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_13]: https://docs.oracle.com/en/java/javase/16/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_14]: https://docs.oracle.com/en/java/javase/24/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html

[^11_15]: https://docs.oracle.com/javase/jp/11/docs/api/java.base/javax/crypto/spec/PBEKeySpec.html