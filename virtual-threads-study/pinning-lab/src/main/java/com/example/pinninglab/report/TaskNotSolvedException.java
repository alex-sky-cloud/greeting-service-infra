package com.example.pinninglab.report;

/**
 * Метод задачи ещё не написан.
 *
 * <p>{@link ReportController} отвечает на это исключение HTTP 501.
 */
public class TaskNotSolvedException extends RuntimeException {

    /**
     * Собирает сообщение с номером задачи и путём к условию.
     *
     * @param taskId номер задачи, например {@code 03.8}
     */
    public TaskNotSolvedException(String taskId) {
        super("Задача " + taskId + " не решена. Условие: docs/virtual-threads-course/03-locks-pinning-additional-tasks.md");
    }
}
