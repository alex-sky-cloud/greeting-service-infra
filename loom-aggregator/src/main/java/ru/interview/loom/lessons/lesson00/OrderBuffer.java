package ru.interview.loom.lessons.lesson00;

/**
 * Задание 5 урока 00. Ограниченная очередь заказов между оформлением и упаковкой.
 *
 * <p>Решение проверяет тест {@code Lesson00BufferExerciseTest}.</p>
 */
public class OrderBuffer {

    private final int capacity;

    /**
     * Создаёт очередь, в которой помещается не больше {@code capacity} заказов.
     *
     * @param capacity наибольшее число заказов в очереди
     */
    public OrderBuffer(int capacity) {
        this.capacity = capacity;
    }

    /**
     * Кладёт заказ в очередь. Если очередь заполнена, метод ждёт, пока другой поток заберёт заказ.
     *
     * @param orderId номер заказа, например {@code "order-1"}
     * @throws InterruptedException если ожидание места прервали
     */
    public void put(String orderId) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Забирает самый давний заказ из очереди. Если очередь пуста, метод ждёт, пока другой поток положит заказ.
     *
     * @return номер заказа
     * @throws InterruptedException если ожидание заказа прервали
     */
    public String take() throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Возвращает, сколько заказов сейчас лежит в очереди.
     *
     * @return размер очереди
     */
    public int size() {
        throw new UnsupportedOperationException("TODO");
    }
}
