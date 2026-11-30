# Контракт equals()

Документ про пять пунктов контракта `equals()`. Во всех первых разделах один и тот же класс `Employee`: у сотрудника одно поле `email`, и два объекта считаются одним сотрудником, когда email совпадает.

Сначала записан сам метод: над каждой строкой `equals()` стоит однострочный комментарий с именем пункта контракта. Потом каждый пункт ещё раз показывает эту же строку и вызов, который до неё доходит.

## Класс Employee и его equals()

Класс `Employee` хранит email. Метод `equals()` получает аргумент `other` и решает, тот ли это сотрудник.

```java

public class Employee {
    private String email;

    public Employee(String email) {
        this.email = email;
    }

    public void changeEmail(String email) {
        this.email = email;
    }

    @Override
    public boolean equals(Object other) {
        // reflexive: employee.equals(employee) возвращает true
        if (this == other) {
            return true;
        }
        // equals(null): employee.equals(null) возвращает false
        if (other == null) {
            return false;
        }
        // getClass: точный класс. Наследник и Employee не равны, оба направления false
        if (getClass() != other.getClass()) {
            return false;
        }
        // отдельного пункта контракта нет: ссылка сохраняется для сравнения email
        Employee that = (Employee) other;
        // symmetric, transitive, consistent: одно поле email слева и справа
        return Objects.equals(email, that.email);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(email);
    }
}
```

`hashCode()` читает тот же email. Зачем это методу `equals()`, сказано в последнем разделе. До него пять пунктов разбираются только по вызовам `equals()`.

Пять пунктов — требования к любому `equals()`. Их формулирует `Object`. Ниже у каждой строки метода стоит имя того пункта, который эта строка выполняет.

**Источник:** https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/lang/Object.html#equals(java.lang.Object)

**Цитата:**

> The equals method implements an equivalence relation on non-null object references:
>
> - It is reflexive: for any non-null reference value x, x.equals(x) should return true.
> - It is symmetric: for any non-null reference values x and y, x.equals(y) should return true if and only if y.equals(x) returns true.
> - It is transitive: for any non-null reference values x, y, and z, if x.equals(y) returns true and y.equals(z) returns true, then x.equals(z) should return true.
> - It is consistent: for any non-null reference values x and y, multiple invocations of x.equals(y) consistently return true or consistently return false, provided no information used in equals comparisons on the objects is modified.
> - For any non-null reference value x, x.equals(null) should return false.

**Перевод:**

> Метод `equals()` задаёт отношение эквивалентности для ссылок, которые не равны `null`.
>
> - **reflexive**: для любой такой ссылки `x` вызов `x.equals(x)` возвращает `true`.
> - **symmetric**: `x.equals(y)` возвращает `true` тогда и только тогда, когда `y.equals(x)` возвращает `true`.
> - **transitive**: если `x.equals(y)` и `y.equals(z)` возвращают `true`, то `x.equals(z)` тоже возвращает `true`.
> - **consistent**: повторные вызовы `x.equals(y)` возвращают один и тот же результат, пока данные, которые `equals()` читает, не изменились.
> - Для любой такой ссылки `x` вызов `x.equals(null)` возвращает `false`.

Строки `equals()` идут сверху вниз.

1. Пункт **reflexive**. Строка `this == other` проверяет, одна ли это ссылка. Для вызова `employee.equals(employee)` слева и справа один объект, метод возвращает `true` и email не читает.
2. Пункт `equals(null)`. Строка `other == null` проверяет, передан ли аргумент `null`. Для вызова `employee.equals(null)` метод возвращает `false`.
3. Проверка `getClass() != other.getClass()` — точный класс объекта слева и точный класс объекта справа. Наследник и `Employee` — разные классы, поэтому оба направления возвращают `false`. До email метод не доходит. Пункт **symmetric** здесь выполнен именно потому, что ответы совпали. Равными эти два объекта строка не считает.
4. Отдельного пункта контракта у этой строки нет. После трёх проверок выше `other` точно является `Employee`. Строка `Employee that = (Employee) other` сохраняет эту ссылку в переменную `that`, чтобы следующая строка прочитала email.
5. Пункты **symmetric**, **transitive** и **consistent**. Строка `Objects.equals(email, that.email)` сравнивает одно и то же поле слева и справа, поэтому оба направления дают один ответ. Сравнение точное, без допуска, поэтому три сотрудника с email `a@b.c` равны каждый с каждым. Пока email не изменился, повторный вызов читает те же строки и возвращает тот же `boolean`. `Objects.equals` возвращает `true` и когда обе строки равны `null`. Обычный вызов `email.equals(that.email)` при `email == null` бросает `NullPointerException`, поэтому здесь стоит `Objects.equals`.

## Reflexive: объект сравнивают с самим собой

Пункт **reflexive** в переопределённом `equals()` — это первая строка метода.

```java

// reflexive: employee.equals(employee) возвращает true
if (this == other) {
    return true;
}
```

Объект `employee` создан так: `new Employee("a@b.c")`. Ссылка `employee` не равна `null`. Вызов — `employee.equals(employee)`.

Слева `this` — это `employee`. Справа `other` — тоже `employee`. Строка `this == other` сравнивает две ссылки на один объект и даёт `true`. Метод возвращает `true` и до email не доходит.

Пункт **reflexive** требует `true` для такого вызова. Эта строка его выполняет.

## equals(null): аргумент вызова равен null

Пункт `equals(null)` в переопределённом `equals()` — это вторая строка метода.

```java

// equals(null): employee.equals(null) возвращает false
if (other == null) {
    return false;
}
```

Объект слева — тот же `employee` с email `a@b.c`. Вызов — `employee.equals(null)`. В аргументе нет объекта. Это не пустое поле внутри `employee`: email у `employee` по-прежнему `a@b.c`.

Строка `this == other` выше уже сравнивает `employee` и `null` и даёт `false`, потому что это разные ссылки. Выполнение доходит до `other == null`. Эта строка даёт `true`, и метод возвращает `false`.

Пункт контракта требует именно `false`. Если строку `other == null` удалить, следующей выполняется `other.getClass()`. У `null` нет класса, и JVM бросает `NullPointerException`. Исключение не является значением `false`.

## Symmetric: та же пара в двух направлениях

Пункт **symmetric** в переопределённом `equals()` закрывают две строки: сравнение класса и сравнение email.

```java

// getClass: точный класс. Наследник и Employee не равны, оба направления false
if (getClass() != other.getClass()) {
    return false;
}
```

```java

// symmetric, transitive, consistent: одно поле email слева и справа
return Objects.equals(email, that.email);
```

Оба объекта — класса `Employee`, оба с email `a@b.c`: `employeeA` и `employeeB`.

Вызов `employeeA.equals(employeeB)` проходит первые две строки: ссылки разные, `employeeB` не равен `null`. Строка `getClass() != other.getClass()` сравнивает `Employee` и `Employee`. Классы совпали, метод не возвращает `false`. Дальше `Objects.equals(email, that.email)` сравнивает `a@b.c` и `a@b.c` и возвращает `true`.

Вызов `employeeB.equals(employeeA)` входит в тот же метод, объекты только поменялись местами. Строка `getClass()` снова видит два класса `Employee`. Строка `Objects.equals` снова читает поле `email` слева и поле `email` справа. Результат снова `true`.

Оба направления вернули `true`, потому что обе строки смотрят на одни и те же данные с обеих сторон. Пункт **symmetric** для этой пары выполнен.

Если класс справа не `Employee`, ответ даёт только строка `getClass()`. Классы разные, метод возвращает `false` и до `Objects.equals` не доходит. Обратный вызов выполняет эту же строку `getClass()` и тоже возвращает `false`. Направление вызова ответ не меняет.

Генератор IntelliJ ставит в переопределённый `equals()` именно строку `getClass() != other.getClass()`, когда оба направления должны дать один ответ. В мастере `Alt+Insert` → `equals() and hashCode()` это выбор `getClass()`, а не `instanceof`.

**Источник:** https://www.jetbrains.com/help/idea/generate-equals-and-hashcode-wizard.html

**Цитата:**

> instanceof expression
> Allows instances of subclasses to equal instances of the superclass
>
> getClass()
> Overriding the generated equals() method does not break its contract

**Перевод:**

> Выражение `instanceof` позволяет экземпляру подкласса быть равным экземпляру суперкласса.
>
> `getClass()`: если сгенерированный `equals()` потом переопределить, контракт метода остаётся выполненным.

## instanceof с Java 16: наследник проходит проверку

<p style="color:#c0392b;"><strong>Внимание.</strong> <code>instanceof</code> в <code>equals()</code> сущности опасен. Наследник заводит свои поля и должен остаться другим объектом. Проверка <code>instanceof Employee</code> его пропускает. При одном email <code>employee.equals(manager)</code> и <code>manager.equals(employee)</code> оба возвращают <code>true</code>. <code>HashMap</code> и <code>HashSet</code> считают это одним ключом: второй <code>put</code> заменяет значение первого, отдельная запись наследника не сохраняется. Для такой сущности в <code>equals()</code> ставят <code>getClass()</code>.</p>

Строка `if (!(other instanceof Employee employee)) return false;` — современная запись той же проверки `instanceof`, не замена `getClass()`. С Java 16 оператор сразу кладёт подошедший объект в переменную `employee`. Отдельное приведение `(Employee) other` больше не пишут. Для `null` проверка даёт `false`, поэтому отдельная строка `other == null` при такой записи не нужна.

```java

@Override
public boolean equals(Object other) {
    // reflexive
    if (this == other) {
        return true;
    }
    // instanceof: Employee и его наследник проходят проверку; null и чужой класс — false
    if (!(other instanceof Employee employee)) {
        return false;
    }
    // symmetric, transitive, consistent: одно поле email
    return Objects.equals(email, employee.email);
}
```

`employeeA` — объект класса `Employee`, `manager` — объект класса-наследника с тем же email `a@b.c`. Наследник своего `equals()` не пишет, поэтому оба вызова входят в метод выше.

`employeeA.equals(manager)` доходит до `instanceof Employee`. Наследник является `Employee`, проверка пропускает объект дальше. Email совпал, метод возвращает `true`.

`manager.equals(employeeA)` входит в тот же метод. `employeeA instanceof Employee` тоже даёт `true`. Email совпал, метод возвращает `true`.

Оба направления вернули `true`. Пункт **symmetric** выполнен, и наследник здесь равен базовому объекту.

Эта запись перестаёт давать один ответ, если наследник заменит `equals()` и потребует свой точный класс. Тогда `employeeA.equals(manager)` всё ещё входит в метод `Employee` и может вернуть `true`, а `manager.equals(employeeA)` входит в метод наследника и возвращает `false`. Поэтому `instanceof` оставляют, когда класс `final` или сам `equals()` объявлен `final`: наследник метод не заменяет. Если наследник должен задавать своё равенство, в методе остаётся `getClass()`.

**Источник:** https://openjdk.org/jeps/394

**Цитата:**

> Using pattern matching instead, we can combine these multiple statements into a single expression, eliminating the repetition and simplifying the control flow:
>
> public final boolean equals(Object o) {
>     return (o instanceof Point other)
>         && x == other.x
>         && y == other.y;
> }

**Перевод:**

> С помощью pattern matching эти несколько операторов собираются в одно выражение, без повтора и с более простым порядком выполнения:
>
> `equals()` объявлен `final`. Условие `o instanceof Point other` одновременно проверяет тип и даёт переменную `other`. Дальше сравниваются поля.

**Источник:** https://docs.oracle.com/javase/tutorial/java/nutsandbolts/op2.html

**Цитата:**

> The instanceof operator compares an object to a specified type. You can use it to test if an object is an instance of a class, an instance of a subclass, or an instance of a class that implements a particular interface.
>
> When using the instanceof operator, keep in mind that null is not an instance of anything.

**Перевод:**

> Оператор `instanceof` сравнивает объект с заданным типом. Им проверяют, является ли объект экземпляром класса, экземпляром подкласса или экземпляром класса, который реализует указанный интерфейс.
>
> `null` не является экземпляром чего бы то ни было.

## Transitive: три сотрудника с одним email

Пункт **transitive** в переопределённом `equals()` — это сравнение email. Та же строка, что закрывает точное совпадение поля.

```java

// symmetric, transitive, consistent: одно поле email слева и справа
return Objects.equals(email, that.email);
```

Пункт говорит про три объекта. Если первый равен второму и второй равен третьему, первый должен быть равен третьему. Три объекта — `employeeA`, `employeeB` и `employeeC`, у каждого email `a@b.c`.

1. `employeeA.equals(employeeB)` доходит до `Objects.equals(email, that.email)`. Обе строки `a@b.c`. Результат `true`.
2. `employeeB.equals(employeeC)` доходит до той же строки. Результат `true`.
3. `employeeA.equals(employeeC)` доходит до той же строки. Результат `true`.

Третий вызов вернул `true`, потому что строка требует полное совпадение email, а не допуск «строки почти одинаковые». Пункт **transitive** для этих трёх объектов выполнен.

## Consistent: повторный вызов

Пункт **consistent** в переопределённом `equals()` — та же строка сравнения email. Повторный вызов читает поле `email` ещё раз.

```java

// symmetric, transitive, consistent: одно поле email слева и справа
return Objects.equals(email, that.email);
```

У `employeeA` и `employeeB` email `a@b.c`. Первый вызов `employeeA.equals(employeeB)` доходит до `Objects.equals` и возвращает `true`. Второй вызов сразу после первого читает те же два поля и тоже возвращает `true`.

Дальше код вызывает `employeeA.changeEmail("c@d.e")`. Поле, которое читает эта строка, стало другим. Третий вызов `employeeA.equals(employeeB)` сравнивает уже `c@d.e` и `a@b.c` и возвращает `false`.

Пункт **consistent** разрешает этот новый ответ: данные, которые читает `Objects.equals`, изменились. Пока `changeEmail` не вызывали, эта строка не имеет права один раз вернуть `true`, а следующий раз `false`.

Если `employeeA` уже лежит в `HashSet`, менять email нельзя по другой причине. `HashSet` выбрал **bucket** по старому `hashCode()`, то есть по `a@b.c`. После `changeEmail` тот же объект остаётся в старом **bucket**, а поиск считает `hashCode()` уже по `c@d.e` и открывает другой **bucket**.

## Три заказа, у которых равенство с допуском

Класс `Order` к `Employee` не относится. У заказа одно поле `price`. Метод `equals()` возвращает `true`, когда цены отличаются не больше чем на 10.

```java

public class Order {
    private final int price;

    public Order(int price) {
        this.price = price;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        Order that = (Order) other;
        return Math.abs(this.price - that.price) <= 10;
    }
}
```

Три заказа: `order100` с ценой 100, `order109` с ценой 109, `order118` с ценой 118.

1. `order100.equals(order109)` считает `Math.abs(100 - 109)`. Разница 9, 9 не больше 10. Метод возвращает `true`.
2. `order109.equals(order118)` считает `Math.abs(109 - 118)`. Разница 9. Метод возвращает `true`.
3. `order100.equals(order118)` считает `Math.abs(100 - 118)`. Разница 18, 18 больше 10. Метод возвращает `false`.

Из первых двух результатов пункт **transitive** требует, чтобы третий вызов тоже вернул `true`. Метод класса `Order` на третьем вызове возвращает `false`. Для этих трёх заказов пункт не выполнен.

## Книга, у которой equals() сравнивает id

Класс `Book` тоже отдельный. Путаница здесь в двух разных `null`.

У новой книги поле `id` ещё не заполнено, оно равно `null`. Сам объект `book`, который вернул `new Book()`, при этом существует: ссылка `book` не равна `null`.

Автор метода решил сравнивать книги по `id` и поставил в начало проверку «если id нет, книга никому не равна».

```java

public class Book {
    private Long id;

    @Override
    public boolean equals(Object other) {
        if (id == null) {
            return false;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        Book that = (Book) other;
        return id.equals(that.id);
    }
}
```

```java

Book book = new Book();
book.equals(book);
```

Вызов `book.equals(book)` входит в `equals()` этого же объекта. Поле `id` равно `null`, первая строка сразу возвращает `false`.

Пункт **reflexive** смотрит не на поле `id`, а на ссылку слева. Ссылка `book` не равна `null`, поэтому `book.equals(book)` должен вернуть `true`. Этот метод возвращает `false`.

Проверка `id == null` не заменяет проверку `other == null` из класса `Employee`. В вызове `book.equals(book)` аргумент `other` — это объект `book`, а `null` лежит только в поле `id`.

## hashCode() по тому же email

Пункт про `hashCode()` в пять пунктов `equals()` не входит. Его спрашивают сразу после них.

**Источник:** https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/lang/Object.html#equals(java.lang.Object)

**Цитата:**

> It is generally necessary to override the hashCode method whenever this method is overridden, so as to maintain the general contract for the hashCode method, which states that equal objects must have equal hash codes.

**Перевод:**

> При переопределении `equals()` обычно нужно переопределить и `hashCode()`, чтобы сохранить контракт `hashCode()`: равные объекты имеют равные hash-коды.

У первого класса `Employee` это уже сделано: `hashCode()` возвращает `Objects.hashCode(email)`. Два объекта с email `a@b.c` получают одно число. `HashSet` по этому числу открывает один **bucket** и уже внутри **bucket** вызывает `equals()`.

Одинаковое число само по себе равенства не означает. Два разных email могут дать один `hashCode()`. Это **collision**: **bucket** один, а `equals()` затем возвращает `false`.

Если `equals()` оставить из `Object`, свой `hashCode()` не пишут. Реализация в `Object` возвращает `true` только когда слева и справа одна ссылка.

**Источник:** https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/lang/Object.html#equals(java.lang.Object)

**Цитата:**

> The equals method for class Object implements the most discriminating possible equivalence relation on objects; that is, for any non-null reference values x and y, this method returns true if and only if x and y refer to the same object (x == y has the value true).

**Перевод:**

> `equals()` класса `Object` возвращает `true` тогда и только тогда, когда `x` и `y` ссылаются на один объект (`x == y` даёт `true`).

Два вызова `new Employee("a@b.c")` для метода из `Object` не равны: это два разных объекта, поля метод не читает. Такой `equals()` оставляют, когда программе нужен конкретный объект в памяти. Когда нужен один сотрудник на один email, используют метод первого класса `Employee` и `hashCode()` по этому же email.

## Фраза для собеседования

`equals()` из `Object` возвращает `true` только для одной и той же ссылки. Свой метод у `Employee` сравнивает email. Контракт состоит из пяти пунктов. `employee.equals(employee)` возвращает `true`. `employee.equals(employeeB)` и обратный вызов возвращают один и тот же результат. Три сотрудника с email `a@b.c` равны каждый с каждым. Повторный вызов не меняет ответ, пока email не изменился. `employee.equals(null)` возвращает `false`. Если `equals()` свой, `hashCode()` считают по тому же email: равные объекты обязаны иметь одно число, а одно число ещё не означает, что объекты равны.
