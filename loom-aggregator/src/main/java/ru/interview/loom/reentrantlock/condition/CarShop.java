package ru.interview.loom.reentrantlock.condition;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Салон: клиент покупает Ferrari или Jaguar.
 * Данные клиента читает внешняя система из H2 в памяти.
 * Склад тоже лежит в H2 в памяти.
 * Покупка ждёт два события на двух Condition.
 */
public class CarShop implements AutoCloseable {

    private static final String USERS_URL = "jdbc:h2:mem:users;DB_CLOSE_DELAY=-1";

    private static final String SHOP_URL = "jdbc:h2:mem:shop;DB_CLOSE_DELAY=-1";

    private final ReentrantLock lock = new ReentrantLock();

    /** Очередь потоков, которые ждут появления автомобиля на складе. */
    private final Condition carInStock = lock.newCondition();

    /** Очередь потоков, которые ждут, пока на счёте хватит денег. */
    private final Condition fundsOnAccount = lock.newCondition();

    private final Connection users;

    private final Connection shop;

    public CarShop() throws SQLException {
        this.users = DriverManager.getConnection(USERS_URL);
        this.shop = DriverManager.getConnection(SHOP_URL);
        createSchema();
    }

    /**
     * Покупает автомобиль и возвращает остаток на счёте клиента.
     * Поток ждёт на carInStock, пока на складе нет нужной модели.
     * Поток ждёт на fundsOnAccount, пока баланс меньше цены.
     */
    public long buy(long clientId, String model) throws InterruptedException {
        lock.lock();
        try {
            /**
             * Цикл проверяет, есть ли выбранная модель на складе.
             */
            while (quantity(model) == 0) {
                System.out.println(threadName() + " " + model + " нет на складе: await carInStock");

                /**
                 * Поток, который взял lock, встаёт в очередь объекта из поля carInStock.
                 * Эта очередь хранит потоки, которые ждут появления автомобиля на складе.
                 */
                carInStock.await();
            }

            long price = priceOf(model);

            /**
             * Цикл проверяет, хватает ли денег на счёте клиента.
             */
            while (balance(clientId) < price) {
                System.out.println(threadName() + " клиент " + clientId + " ждёт деньги: await fundsOnAccount");

                /**
                 * Поток, который взял lock, встаёт в очередь объекта из поля fundsOnAccount.
                 * Эта очередь хранит потоки, которые ждут пополнения счёта.
                 */
                fundsOnAccount.await();
            }

            takeOne(model);
            long remaining = debit(clientId, price);
            System.out.println(threadName() + " купил " + model + ", остаток " + remaining);

            /**
             * Остаток вычисляется внутри try.
             * Блок finally отпускает lock до того, как вызывающий код получит return.
             */
            return remaining;
        } catch (SQLException exception) {
            throw new IllegalStateException(exception);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Кладёт автомобили на склад и будит потоки из очереди carInStock.
     */
    public void restock(String model, int count) {
        lock.lock();
        try {
            addStock(model, count);
            System.out.println(threadName() + " склад: +" + count + " " + model + ", signal carInStock");

            /**
             * На складе появились автомобили.
             * Будим все потоки из очереди объекта из поля carInStock.
             */
            carInStock.signalAll();
        } catch (SQLException exception) {
            throw new IllegalStateException(exception);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Пополняет счёт клиента и будит потоки из очереди fundsOnAccount.
     */
    public void deposit(long clientId, long amount) {
        lock.lock();
        try {
            addBalance(clientId, amount);
            System.out.println(threadName() + " счёт " + clientId + ": +" + amount + ", signal fundsOnAccount");

            /**
             * На счёте появились деньги.
             * Будим все потоки из очереди объекта из поля fundsOnAccount.
             */
            fundsOnAccount.signalAll();
        } catch (SQLException exception) {
            throw new IllegalStateException(exception);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void close() throws SQLException {
        users.close();
        shop.close();
    }

    private void createSchema() throws SQLException {
        try (Statement userStatement = users.createStatement()) {
            userStatement.execute("""
                    CREATE TABLE client (
                        id BIGINT PRIMARY KEY,
                        name VARCHAR(64) NOT NULL,
                        balance BIGINT NOT NULL
                    )
                    """);
            userStatement.execute("INSERT INTO client VALUES (1, 'Anna', 100000)");
            userStatement.execute("INSERT INTO client VALUES (2, 'Boris', 10000)");
        }

        try (Statement shopStatement = shop.createStatement()) {
            shopStatement.execute("""
                    CREATE TABLE warehouse (
                        model VARCHAR(32) PRIMARY KEY,
                        quantity INT NOT NULL,
                        price BIGINT NOT NULL
                    )
                    """);
            shopStatement.execute("INSERT INTO warehouse VALUES ('Ferrari', 0, 80000)");
            shopStatement.execute("INSERT INTO warehouse VALUES ('Jaguar', 1, 90000)");
        }
    }

    /**
     * Внешняя система: читает баланс клиента из H2.
     */
    private long balance(long clientId) throws SQLException {
        try (PreparedStatement statement = users.prepareStatement("SELECT balance FROM client WHERE id = ?")) {
            statement.setLong(1, clientId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("нет клиента " + clientId);
                }
                return rows.getLong("balance");
            }
        }
    }

    private long debit(long clientId, long price) throws SQLException {
        try (PreparedStatement statement = users.prepareStatement(
                "UPDATE client SET balance = balance - ? WHERE id = ?")) {
            statement.setLong(1, price);
            statement.setLong(2, clientId);
            statement.executeUpdate();
        }
        return balance(clientId);
    }

    private void addBalance(long clientId, long amount) throws SQLException {
        try (PreparedStatement statement = users.prepareStatement(
                "UPDATE client SET balance = balance + ? WHERE id = ?")) {
            statement.setLong(1, amount);
            statement.setLong(2, clientId);
            statement.executeUpdate();
        }
    }

    private int quantity(String model) throws SQLException {
        try (PreparedStatement statement = shop.prepareStatement("SELECT quantity FROM warehouse WHERE model = ?")) {
            statement.setString(1, model);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("нет модели " + model);
                }
                return rows.getInt("quantity");
            }
        }
    }

    private long priceOf(String model) throws SQLException {
        try (PreparedStatement statement = shop.prepareStatement("SELECT price FROM warehouse WHERE model = ?")) {
            statement.setString(1, model);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalArgumentException("нет модели " + model);
                }
                return rows.getLong("price");
            }
        }
    }

    private void takeOne(String model) throws SQLException {
        try (PreparedStatement statement = shop.prepareStatement(
                "UPDATE warehouse SET quantity = quantity - 1 WHERE model = ?")) {
            statement.setString(1, model);
            statement.executeUpdate();
        }
    }

    private void addStock(String model, int count) throws SQLException {
        try (PreparedStatement statement = shop.prepareStatement(
                "UPDATE warehouse SET quantity = quantity + ? WHERE model = ?")) {
            statement.setInt(1, count);
            statement.setString(2, model);
            statement.executeUpdate();
        }
    }

    private static String threadName() {
        return Thread.currentThread().getName();
    }
}
