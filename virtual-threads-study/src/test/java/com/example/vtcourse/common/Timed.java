package com.example.vtcourse.common;

import java.time.Duration;

/**
 * Результат замера: значение, которое вернул вызов (или исключение, которое он бросил), и время вызова.
 *
 * @param value значение вызова или исключение
 * @param took  сколько длился вызов
 */
public record Timed<T>(T value, Duration took) {
}
