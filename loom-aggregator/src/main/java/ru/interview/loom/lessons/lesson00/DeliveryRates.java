package ru.interview.loom.lessons.lesson00;

/**
 * Задание 4 урока 00. Цена доставки по плану. Тарифы загружаются из {@link RateClient} один раз.
 *
 * <p>Решение проверяет тест {@code Lesson00RatesExerciseTest}.</p>
 */
public class DeliveryRates {

    private final RateClient client;

    public DeliveryRates(RateClient client) {
        this.client = client;
    }

    /**
     * Возвращает цену доставки для плана, например {@code "standard"}.
     *
     * @param plan имя плана
     * @return цена доставки
     * @throws InterruptedException если ожидание загрузки тарифов прервали
     */
    public int rate(String plan) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }
}
