# Кракозябры вместо кириллицы в консоли Run

Документ разбирает вывод вида `carrier threads ������, ��� virtual threads: true` после запуска `ru.interview.loom.Main` зелёной кнопкой в IntelliJ IDEA. Код класса здесь ни при чём. Ломается кодировка `System.out`.

## Как выглядит сбой

Среда печатает:

```text

virtual threads: 1000
carrier threads: 8
carrier threads ������, ��� virtual threads: true
```

В исходнике строка такая:

```text

carrier threads меньше, чем virtual threads: true
```

Латиница и цифры читаются. Русские буквы превращаются в `�`. Это не `Exception` и не ошибка компиляции. JVM пишет байты одной кодировки, консоль Run читает их как другую.

## Как это происходит

1. Файл `Main.java` лежит в UTF-8. Статус UTF-8 внизу окна IntelliJ IDEA относится к этому файлу, а не к консоли Run.
2. Компилятор сохраняет строку в `.class` правильно. К запуску `main` исходник уже ни при чём.
3. На русской Windows у JDK 27 свойство `native.encoding` равно `Cp1251`. Без явных флагов `System.out` пишет кириллицу в `Cp1251`.
4. Консоль Run в IntelliJ IDEA читает байты как UTF-8.
5. Байт кириллицы из `Cp1251` для UTF-8 невалиден. Декодер ставит символ замены `�`.

Поэтому «меньше, чем» превращается в `������, ���`.

## Как исправить в IntelliJ IDEA

Нужна конфигурация запуска `ru.interview.loom.Main` типа Application. В её VM options надо передать кодировку вывода.

1. Откройте **Run | Edit Configurations**.
2. Слева выберите **Application → `ru.interview.loom.Main`**.
3. Нажмите **Modify options**.
4. В разделе Java выберите **Add VM options**.
5. В появившееся поле вставьте одну строку:

```text

-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8
```

6. Нажмите **Apply**, затем **Run**.

После этого JVM пишет `System.out` и `System.err` в UTF-8. Консоль Run показывает «меньше, чем».

Флаг `--enable-preview` сюда не добавляйте. Он нужен `StructuredTaskScope`, а не кириллице. Этот `Main` вызывает только `Thread.ofVirtual()`.

## Чего менять не нужно

Код `Main.java` менять не нужно. Кодировку файла внизу окна тоже не нужно. Она уже UTF-8 и на вывод `System.out` не влияет.

Если JRE конфигурации всё ещё JDK 17, сначала поставьте JDK 27. Иначе снова будет `LinkageError`. Это другая шпаргалка: `linkageerror-loading-main.md`.
