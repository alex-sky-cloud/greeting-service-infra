package ru.interview.loom.lessons.lesson00;

/**
 * Задание 3 урока 00. Единственный принтер чеков на кассе.
 *
 * <p>Решение проверяет тест {@code Lesson00PrinterExerciseTest}.</p>
 */
public class ReceiptPrinter {

    /**
     * Печать одного чека длится 200 миллисекунд. Пока принтер печатает, другой вызов не ждёт:
     * метод сразу возвращает {@code false}.
     *
     * @param receipt текст чека
     * @return {@code true}, если чек напечатан; {@code false}, если принтер занят
     * @throws InterruptedException если сон во время печати прервали
     */
    public boolean print(String receipt) throws InterruptedException {
        throw new UnsupportedOperationException("TODO");
    }

    /**
     * Возвращает текст последнего напечатанного чека. Если ни один чек ещё не напечатан, возвращает {@code null}.
     *
     * @return текст чека или {@code null}
     */
    public String lastPrinted() {
        throw new UnsupportedOperationException("TODO");
    }
}
