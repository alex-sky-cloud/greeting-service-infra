package com.example.vtcourse.common;

/** Действие теста без результата, которое может бросить проверяемое исключение. */
@FunctionalInterface
public interface ThrowingAction {

    void run() throws Exception;
}
