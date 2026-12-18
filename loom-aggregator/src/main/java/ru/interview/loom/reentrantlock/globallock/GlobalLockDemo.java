package ru.interview.loom.reentrantlock.globallock;

/**
 * <b>Место в документе.</b> Пример находится в файле lock-granularity.docx, в разделе «3. Вариант A: один общий замок». В тексте документа этот пример назван файлом v5/BankLock.java.
 *
 * <p><b>Для чего нужен класс.</b> Класс GlobalLockDemo запускает пример. Это вариант A с общим замком через ReentrantLock. Он создаёт счета, запускает потоки с переводами и печатает итоговые балансы.
 */
public class GlobalLockDemo {

    /**
     * Создаёт четыре счёта и запускает три потока с переводами.
     *
     * <p><b>Что делает метод.</b> Метод создаёт счета Иванова, Петрова, Сидорова и магазина с балансом 1000 у каждого. Затем он запускает три потока, и каждый поток вызывает transfer класса GlobalLockBank.
     *
     * <p>Поток 1 переводит 100 со счёта Иванова на счёт Петрова, а поток 2 переводит 300 со счёта Петрова на счёт Иванова. Поток 3 переводит 500 со счёта Сидорова на счёт магазина.
     *
     * <p>Метод ждёт все три потока через join и печатает строку «итог» с балансами.
     *
     * <p><b>Что смотреть в консоли.</b> Переводы идут по очереди, потому что замок общий. Поток 3 заканчивает примерно на 612 мс. В конце баланс Иванова равен 1200, Петрова 800, Сидорова 500, а магазина 1500.
     *
     * @param args аргументы командной строки, в этом примере они не используются
     * @throws InterruptedException если поток main был прерван во время ожидания
     */
    public static void main(String[] args) throws InterruptedException {
        var ivanov = new GlobalLockAccount("BY20ALFA30120000000000000001", 1000);  // счёт Иванова
        var petrov = new GlobalLockAccount("BY86BPSB30120000000000000002", 1000);  // счёт Петрова
        var sidorov = new GlobalLockAccount("BY44MTBK30120000000000000003", 1000); // счёт Сидорова
        var shop = new GlobalLockAccount("BY71PJCB30120000000000000004", 1000);    // счёт магазина

        // поток 1 и поток 2 работают со счетами Иванова и Петрова в разных направлениях
        Thread thread1 = Thread.ofPlatform().name("поток-1").start(() -> GlobalLockBank.transfer(ivanov, petrov, 100));
        Thread thread2 = Thread.ofPlatform().name("поток-2").start(() -> GlobalLockBank.transfer(petrov, ivanov, 300));

        // поток 3 работает со счетами Сидорова и магазина, они не пересекаются с первыми двумя
        Thread thread3 = Thread.ofPlatform().name("поток-3").start(() -> GlobalLockBank.transfer(sidorov, shop, 500));

        thread1.join(); // ждём все переводы
        thread2.join();
        thread3.join();

        System.out.println("итог: Иванов = " + ivanov.balance + ", Петров = " + petrov.balance
                + ", Сидоров = " + sidorov.balance + ", магазин = " + shop.balance);
    }

    /**
     * Закрытый конструктор, который запрещает создавать объекты класса GlobalLockDemo.
     * <p>Класс нужен только ради статического метода main, который запускает пример, поэтому создавать его объекты не нужно. Конструктор объявлен явно, чтобы это было видно в коде.
     */
    private GlobalLockDemo() {
    }
}
