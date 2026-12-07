package ru.interview.loom.model;

/**
 * Новость из одного источника.
 *
 * @param source   источник, например {@code reuters}
 * @param headline заголовок
 */
public record NewsItem(String source, String headline) {
}
