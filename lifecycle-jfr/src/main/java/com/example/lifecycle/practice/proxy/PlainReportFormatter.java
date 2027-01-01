package com.example.lifecycle.practice.proxy;

import org.springframework.stereotype.Service;

/**
 * Обычный {@code @Service} без {@code @Transactional}, {@code @Async} и аспектов.
 *
 * <ul>
 *     <li>на шаге 9 proxy не создаётся.</li>
 * </ul>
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
