# Два объекта String в **new String**("java")

Класс `NewStringJava` показывает, чем объект **литерала** `"java"` отличается от объекта **new String**("java").

## Два поля

- Поле `created` хранит результат **new String**("java").
- Поле `literal` хранит результат **литерала** `"java"`.

## Зачем поля держат ссылки

1. Поля держат обе ссылки, чтобы оба объекта `String` остались живыми в **куче**.
2. **Сборщик мусора** не удаляет оба объекта `String`, `created` и `literal`, потому что поля экземпляра класса `NewStringJava` держат на них ссылки.
3. Поэтому оба объекта видны в профилировщике, а не пропадают из **дампа**.

## Два объекта и одна запись

1. **Литерал** `"java"` — один объект `String`.
2. Оператор `new` создаёт второй объект `String`.
3. После вызова **intern** в таблице **string pool** остаётся одна запись `java`.

## Java-стек

1. Java-стек метода `main` не содержит имя **StringTable**::**intern**, потому что JVM выполняет **StringTable**::**intern** как нативный код C++.
2. Java-стек показывает только Java-методы.
3. Команда **jcmd** `GC.heap_dump` снимает **дамп кучи** после запуска класса `NewStringJava`.
4. К моменту команды **jcmd** `GC.heap_dump` вызов **StringTable**::**intern** в методе `main` уже завершился.
5. Поэтому стек метода `main` не показывает **StringTable**::**intern**.

В **байткоде** метода `main` загрузка **литерала** `java` видна как инструкция **ldc** (как это сделать):
  - Команда **javap** с флагами `-c -p` печатает **байткод** метода `main` класса `NewStringJava`.
  - Исходный файл класса — `profiling-study/src/main/java/com/example/profcourse/stringpool/NewStringJava.java`.
  - Команда **javac** из раздела «Собрать класс» записывает скомпилированный класс в каталог `build/stringpool`.

Выполните в Git Bash.

```bash

cd /d/Project_infra/greeting-service-infra/profiling-study


```

`cd` — делает текущим каталог проекта.

В начале метода `main` вывод **javap** такой.

```text
public static void main(java.lang.String[]) throws java.lang.InterruptedException;
  Code:
     0: new           #16                 // class java/lang/String
     3: dup
     4: ldc           #18                 // String java
     6: invokespecial #20                 // Method java/lang/String."<init>":(Ljava/lang/String;)V
```

 - Инструкция `new` создаёт объект **new String**.
 - Инструкция `dup` копирует ссылку на этот объект на стеке операндов.
 - В **байткоде** метода `main` на смещении 4 стоит инструкция **ldc** номер 18 с комментарием `String java`.

Номера `#16` и `#18` — номера записей **constant pool** этого класса.

## Схема

```plantuml
@startuml
skinparam dpi 140
skinparam defaultFontSize 18
skinparam shadowing false

object "StringTable" as table
object "String литерала java" as literal
object "String из new" as created
object "NewStringJava demo" as demo

table --> literal : одна запись
demo --> created : поле created
demo --> literal : поле literal
created ..> literal : вызов intern возвращает эту ссылку
@enduml
```

`dpi` — задаёт плотность рисунка.

`defaultFontSize` — задаёт размер шрифта.

`shadowing false` — отключает тень у блоков.

1. JVM по инструкции **ldc** кладёт в таблицу **string pool** ссылку на объект **литерала**.
2. Оператор `new` создаёт второй объект. Конструктор получает ссылку на **литерал**.
3. Поле `created` смотрит на второй объект. Поле `literal` смотрит на объект **литерала**.
4. `created == literal` даёт false. `created.intern() == literal` даёт true.

## Собрать класс

Нужен **JDK** 17, каталог `/c/jdk-17`.

1. Откройте Git Bash.
2. Выполните команды ниже.

```bash

cd /d/Project_infra/greeting-service-infra/profiling-study
mkdir -p build/stringpool
/c/jdk-17/bin/javac -encoding UTF-8 -d build/stringpool src/main/java/com/example/profcourse/stringpool/NewStringJava.java
/c/jdk-17/bin/javap -c -p -classpath build/stringpool com.example.profcourse.stringpool.NewStringJava
```

**javac** — утилита **JDK**. Утилита **javac** компилирует файл `NewStringJava.java` в класс.

**javap** — утилита **JDK**. Утилита **javap** печатает **байткод** класса.

`-p` — ключ команды `mkdir`. Ключ создаёт недостающие каталоги и не завершает команду ошибкой, если каталог уже есть.

`-encoding UTF-8` — ключ утилиты **javac**. Ключ задаёт чтение исходного файла в кодировке UTF-8.

`-d` — ключ утилиты **javac**. Ключ записывает класс в каталог `build/stringpool`.

`-c` — ключ утилиты **javap**. Ключ печатает **байткод**.

`-p` — ключ утилиты **javap**. Ключ печатает закрытые члены класса.

`-classpath` — ключ утилиты **javap**. Ключ указывает каталог, где лежит класс.

В методе `main` у строки **new String**("java") подряд идут такие инструкции:

- `new` создаёт объект `String`.
- `dup` копирует ссылку на стеке операндов.
- **ldc** загружает **литерал**.
- `invokespecial` вызывает конструктор `String(String)`.

```text
new           #16                 // class java/lang/String
dup
ldc           #18                 // String java
invokespecial #20                 // Method java/lang/String."<init>":(Ljava/lang/String;)V
```

В **байткоде** метода `main` на смещении 4 стоит инструкция **ldc** номер 18 с комментарием `String java`.

## Увидеть два объекта

1. В первом окне Git Bash запустите класс. Процесс живёт три минуты. Метод `main` класса `NewStringJava` при аргументе `hold` вызывает `Thread.sleep(180000)`. Вызов `Thread.sleep(180000)` не даёт процессу завершиться сразу. Поэтому объекты `String` остаются в **куче** для профилирования.

```bash

cd /d/Project_infra/greeting-service-infra/profiling-study
/c/jdk-17/bin/java -cp build/stringpool com.example.profcourse.stringpool.NewStringJava hold
```

**java** — утилита **JDK**. Утилита **java** запускает класс `NewStringJava`.

`-cp` — ключ утилиты **java**. Ключ указывает каталог `build/stringpool`, где лежит класс.

В метод **main** передаётся `String[] args`.

`String[] args` — массив аргументов командной строки, которые можно передать при запуске.

Поэтому в команде запуска указан `hold` как аргумент.

`hold` — при этом аргументе метод **main** вызывает `Thread.sleep(180000)`.

2. Сверьте вывод.

Число `identity created` и число `identity literal` в одном запуске должны отличаться друг от друга.

При новом запуске оба числа могут отличаться от чисел `1670782018` и `1706377736` в примере ниже.

```text
created == literal: false
created.intern() == literal: true
identity created: 1670782018
identity literal: 1706377736
```

Числа `1670782018` и `1706377736` — **identity hash code** объектов **String**.

Метод `System.identityHashCode` вычислил эти числа. Метод `System.out.println` в методе **main** напечатал их.

Это не результат `hashCode()`. Метод `hashCode()` класса **String** считает число по буквам, поэтому у двух объектов с текстом `java` он одинаковый.

3. Прочитайте два результата.

- `false` значит, что поле `created` и поле `literal` смотрят на разные объекты `String`.
- `true` значит, что **intern**() вернул объект **литерала**.

**intern** — метод класса **String**. Класс `NewStringJava` вызывает его явно через `created.intern()`.

Метод **intern** ищет в **string pool** строку с тем же содержимым. **Литерал** `java` уже лежит в **string pool**, поэтому **intern** возвращает ссылку на этот **литерал** и не создаёт новый объект.

## Увидеть одну запись в **string pool**

1. Во втором окне Git Bash, пока первое окно ещё работает, выполните команды ниже.

```bash

/c/jdk-17/bin/jcmd -l
/c/jdk-17/bin/jcmd <pid> VM.stringtable -verbose=true | grep ': java$'
```

**jcmd** — консольная утилита **JDK** для управления запущенной JVM.

`-l` — ключ утилиты **jcmd**. Ключ заставляет **jcmd** печатать список живых Java-процессов с номерами.

**VM.stringtable** — команда утилиты **jcmd**. Команда печатает таблицу строк запущенной JVM.

`-verbose=true` — ключ команды **VM.stringtable**. Ключ печатает содержимое каждой строки таблицы.

`grep ': java$'` — оставляет строки, которые заканчиваются на `: java`.


```bash

$ /c/jdk-17/bin/jcmd -l
7808 com.intellij.idea.Main
11412 jdk.jcmd/sun.tools.jcmd.JCmd -l
17896 com.example.profcourse.stringpool.NewStringJava hold

```

```bash

$ /c/jdk-17/bin/jcmd 17896 VM.stringtable -verbose=true | grep ': java$'
4: java

```


2. Подставьте `<pid>` — номер из строки `com.example.profcourse.stringpool.NewStringJava hold`.
3. Проверьте вывод.

- Строка вывода одна: `4: java`.
- Число `4` — длина текста `java`.
- Второй объект `String`, который создал оператор `new`, в таблицу **string pool** не входит.

## **Дамп кучи** и **VisualVM**

1. В том же живом процессе снимите **дамп кучи**.

```bash

/c/jdk-17/bin/jcmd <pid> GC.heap_dump /d/Project_infra/greeting-service-infra/profiling-study/build/stringpool/new-string.hprof
```

**GC.heap_dump** — команда утилиты **jcmd**. Команда записывает **дамп кучи** в файл по пути, который стоит следующим аргументом.

2. Учтите ограничение **jcmd**.

- **jcmd** не перезаписывает уже существующий файл.
- Перед повторным **дампом** старый `new-string.hprof` нужно удалить.

3. Откройте **VisualVM** из темы 03, с тем же **JDK**, которым запущен класс.

```bash

/c/visualvm_2110/bin/visualvm.exe --jdkhome /c/jdk-17
```

`--jdkhome` — ключ **VisualVM**. Ключ указывает каталог **JDK**, которым запущен класс.

Если **VisualVM** пишет `java.io.FileNotFoundException` про файл `lock` в `C:\Users\sky\AppData\Roaming\VisualVM`, причина в правах. Каталог `Roaming\VisualVM\2.1.10` принадлежит администраторам, и у пользователя нет права записи в этот каталог.

**VisualVM** в этом случае запускайте с ключом `--userdir`. Ключ указывает каталог в `Local`, куда **VisualVM** может записать файл `lock`.

```bash

/c/visualvm_2110/bin/visualvm.exe --userdir /c/Users/sky/AppData/Local/VisualVM/2.1.10 --jdkhome /c/jdk-17
```

`--userdir` — ключ **VisualVM**. Ключ указывает каталог, куда **VisualVM** записывает файл `lock`.

4. В **VisualVM** откройте **дамп кучи**.

   1. File → Load. Выбрать `build/stringpool/new-string.hprof`.
   2. В списке под надписью **Heap Dump** выбрать **Objects**. В поле **Class Filter** внизу набрать `NewStringJava`.
   3. Раскрыть класс `com.example.profcourse.stringpool.NewStringJava` плюсом слева. У класса `NewStringJava` один экземпляр `NewStringJava#1`. На этот экземпляр ссылается статическое поле `demo`.
   4. Раскрыть `NewStringJava#1`, затем `<fields>`. У экземпляра два поля типа `java.lang.String`: `created` и `literal`. Это разные объекты `String`, например `String#1968` и `String#1969`. Текст у обоих объектов `java`.
   5. Поле `literal` — объект, на который смотрит запись пула. Поле `created` — объект оператора `new`. Поле `value` у обоих объектов ссылается на один массив `byte[]`.

5. В том же списке под надписью **Heap Dump** выберите **Threads**.

- Представление **Threads** в **VisualVM** показывает Java-методы на момент **дампа**.
- Представление **Threads** не показывает **StringTable**::**intern**, потому что JVM выполняет **StringTable**::**intern** как нативный код C++.
- К моменту **дампа** вызов **StringTable**::**intern** в методе `main` уже завершился.

## **Mark word**

Файл **hprof** не хранит заголовок объекта. Поэтому **VisualVM** не показывает **mark word**.

**Mark word** живого объекта показывает библиотека **JOL**. Шаги описаны в документе `mark-word-jol.md` в этом же каталоге.

В каталоге **JDK** 17 файла `/c/jdk-17/bin/jmc.exe` нет. Установленный **JMC** открывает **hprof** плагином **JOverflow**. Для `new-string.hprof` плагин **JOverflow** показал окно `Could not open` с ошибкой `"factory" is null`. **Mark word** **JMC** не показывает.

**JFR** тоже не записывает **mark word**. Событие аллокации не содержит **identity hash code**. Флаг `-XX:+PrintFlagsFinal` печатает флаги JVM и не печатает заголовок объекта.

`GetObjectMonitorUsage` — функция **JVMTI**. Функция возвращает данные монитора объекта. Функция не возвращает **mark word**.

`Unsafe.getInt` может прочитать первое слово живого объекта в JVM. Файл **hprof** этого слова не содержит. Для учебного разбора вызов не нужен.

На собеседовании достаточно двух фактов.

1. **Identity hash code** хранится в **mark word**.
2. JVM вычисляет это число лениво, при первом вызове `System.identityHashCode` или непереопределённого `Object.hashCode`.

## Запись **JFR**

Без аргумента `hold` метод `main` сразу заканчивается. JVM при выходе пишет файл `demo.jfr`.

```bash

cd /d/Project_infra/greeting-service-infra/profiling-study
/c/jdk-17/bin/java -XX:StartFlightRecording=filename=demo.jfr -cp build/stringpool com.example.profcourse.stringpool.NewStringJava
```

`-XX:StartFlightRecording` — ключ JVM. Ключ включает запись **JFR**. `filename` задаёт файл, куда JVM пишет запись при выходе. Файл `demo.jfr` появляется в каталоге `profiling-study`.

В каталоге **JDK** 17 файла `jmc.exe` нет. Запись открывает установленный **JMC**.

```bash

/c/jdk/jmc/jmc.exe -open /d/Project_infra/greeting-service-infra/profiling-study/demo.jfr
```

`-open` — ключ **JMC**. Ключ открывает файл записи.

В **JMC** вкладка `demo.jfr`. Слева пункт **Event Browser**. Событие `jdk.ObjectAllocationSample` показывает класс объекта в поле `objectClass` и вес выборки в поле `weight`.

В проверочной записи было одно такое событие, для класса `java.lang.invoke.MethodType`. Двух объектов `java.lang.String`, литерала `java` и объекта `new String("java")`, в выборке нет. Запись короткая, а событие берёт редкие образцы, не каждый объект.

Событие `jdk.ObjectAllocationInNewTLAB` по умолчанию выключено. Его включает параметр `jdk.ObjectAllocationInNewTLAB#enabled=true` в ключе `-XX:StartFlightRecording`. Событие срабатывает, когда поток берёт новый **TLAB**. В поле `objectClass` стоит класс объекта, из-за которого поток взял этот **TLAB**. В проверочной записи с этим параметром двух объектов `java` нет. Поля события: `objectClass`, `allocationSize`, `tlabSize`.

**Mark word** в **JFR** нет. **Identity hash code** в событиях нет. Поля `hash` объекта `String` в записи тоже нет. Эти числа по-прежнему печатает `System.identityHashCode` в выводе программы.

## Отладчик **IntelliJ IDEA**

**Mark word** в окне **Debug** не показывается. У объекта `String` нет поля `_mark` и нет панели **Object header**.

Точка останова стоит на строке 35, сразу после двух вызовов `System.identityHashCode`.

1. Откройте `NewStringJava.java`.
2. Щёлкните по полосе слева от строки 35. Появится красная точка останова.
3. Нажмите жука у метода `main` или пункт меню **Run → Debug**.
4. Внизу откроется окно **Debug**. Вкладка **Variables**.
5. Раскройте `demo`, затем `created` и `literal`.

У каждого `String` видны поля `value`, `coder`, `hash` и `hashIsZero`. Поле `hash` — кэш `hashCode` по буквам. Метод `hashCode` заполняет это поле при первом вызове. До этого поле `hash` равно `0`.

Число **identity hash code** смотрите отдельно.

1. В панели **Debug** нажмите **Evaluate Expression** или клавиши `Alt+F8`.
2. Введите `System.identityHashCode(demo.created)` и нажмите **Evaluate**.
3. Повторите выражение для `demo.literal`.

Эти два числа разные. Они не связаны с полем `hash`. Отладчик печатает уже вычисленное число и не показывает биты **mark word**, в которых JVM его хранит.

Надпись `String@123` в **Variables** — номер объекта внутри **IntelliJ IDEA**. Это не **identity hash code**.

`jdb` на той же строке 35 показывает тот же список полей `String`. **Mark word** в `jdb` тоже нет.
