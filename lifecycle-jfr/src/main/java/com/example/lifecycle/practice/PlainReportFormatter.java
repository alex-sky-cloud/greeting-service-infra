package com.example.lifecycle.practice;

import org.springframework.stereotype.Service;

/**
 * Обычный {@code @Service} без {@code @Transactional}, {@code @Async} и аспектов.
 *
 * <p>На шаге 9 proxy не создаётся.</p>
 */
@Service
public class PlainReportFormatter {

    /**
     * @param raw сырой текст
     * @return текст без крайних пробелов
     */
    public String format(String raw) {
        return raw.trim();
    }
}
