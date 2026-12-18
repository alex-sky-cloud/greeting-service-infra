# Примеры к документу «Общий замок против лока на каждый счёт»

Здесь лежат примеры из документа в виде исходников для проекта `loom-aggregator`. Все примеры находятся в пакете `ru.interview.loom.reentrantlock`, и у каждого варианта есть свой подпакет. У каждого класса своё уникальное имя, поэтому импорты в IDE не путаются. Это чистый Java код без Spring аннотаций. Нужен JDK 27.

## Как скопировать в проект

Скопируйте папку `src` из этого архива в корень проекта `loom-aggregator`. Папка `src/main/java/ru/interview/loom/reentrantlock` встанет рядом с папками `client`, `config` и другими пакетами проекта. Существующие файлы проекта при этом не меняются. После этого откройте нужный класс с `main` и запустите его из IDE.

## Соответствие файлам документа

| Пакет | Класс с main | Старый файл | Раздел документа |
|---|---|---|---|
| `ru.interview.loom.reentrantlock.globalsync` | `GlobalSyncDemo` | `v5/Bank.java` | 3. Вариант A: один общий замок |
| `ru.interview.loom.reentrantlock.globallock` | `GlobalLockDemo` | `v5/BankLock.java` | 3. Вариант A: один общий замок |
| `ru.interview.loom.reentrantlock.unordered` | `UnorderedDemo` | `v6/Bank.java` | 4. Вариант B: свой лок у каждого счёта без порядка |
| `ru.interview.loom.reentrantlock.ordered` | `OrderedDemo` | `v6/BankOrdered.java` | 5. Вариант C: единый порядок через compareTo по IBAN |
| `ru.interview.loom.reentrantlock.whywait` | `WhyWaitDemo` | `WhyWait.java` | Почему поток не берёт второй счёт, пока первый занят |

Класс `UnorderedDemo` специально зависает, потому что показывает deadlock. Остановить его можно через Ctrl+C или красной кнопкой Stop в IDE.

## Как запустить из командной строки

Выполните команды из корня проекта `loom-aggregator`.

Компиляция всех классов:

```bash

javac -encoding UTF-8 -d out $(find src/main/java/ru/interview/loom/reentrantlock -name "*.java")
```

Запуск вариантов:

```bash

java -cp out ru.interview.loom.reentrantlock.globalsync.GlobalSyncDemo
java -cp out ru.interview.loom.reentrantlock.globallock.GlobalLockDemo
java -cp out ru.interview.loom.reentrantlock.ordered.OrderedDemo
java -cp out ru.interview.loom.reentrantlock.whywait.WhyWaitDemo
timeout 5 java -cp out ru.interview.loom.reentrantlock.unordered.UnorderedDemo
```
