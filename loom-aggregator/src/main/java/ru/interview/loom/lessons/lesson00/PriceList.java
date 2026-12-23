package ru.interview.loom.lessons.lesson00;

import java.util.List;

/**
 * Задание 2 урока 00. Прайс склада: цена по артикулу и сумма по списку артикулов.
 *
 * <p>Решение проверяет тест {@code Lesson00PriceListExerciseTest}.</p>
 */
public class PriceList {

    /**
     * Записывает цену артикула.
     *
     * @param sku артикул, например {@code "box-1"}
     * @param price цена в рублях
     */
    public void put(String sku, int price) {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Возвращает цену артикула.
     *
     * @param sku артикул
     * @return цена в рублях
     */
    public int priceOf(String sku) {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Складывает цены всех артикулов из списка. Для каждого артикула метод вызывает {@link #priceOf}.
     *
     * @param skus список артикулов
     * @return сумма цен
     */
    public int sum(List<String> skus) {
        throw new UnsupportedOperationException("TODO");
    }
}
