package com.example.pinninglab.report;

import org.springframework.stereotype.Service;

/**
 * Задача 03.8: вызвать библиотеку PDF так, чтобы её C-код не держал carrier запроса.
 *
 * <p>Почему поток HTTP-запроса нельзя вести в {@code engine.render}:
 * <ul>
 *     <li>HTTP-запрос приходит в виртуальный поток Tomcat;</li>
 *     <li>если этот поток сам вызовет {@code engine.render}, native frame ляжет на его стек;</li>
 *     <li>метод {@link #render(String, String)} должен отдать печать другому потоку;</li>
 *     <li>поток запроса ждёт результат в Java-коде, например через {@code Future.get()}.</li>
 * </ul>
 *
 * <p>Условие — {@code docs/virtual-threads-course/03-locks-pinning-additional-tasks.md}, задача 03.8.
 */
@Service
public class IsolatedPdfService {

    /**
     * Каталог движков PDF.
     *
     * <p>Задача 03.8 берёт реализацию по имени через {@code engines.byName} и вызывает {@code render} не в потоке HTTP-запроса.
     */
    private final PdfEngines engines;

    /**
     * Сохраняет каталог движков PDF.
     *
     * @param engines варианты библиотеки PDF
     */
    public IsolatedPdfService(PdfEngines engines) {
        this.engines = engines;
    }

    /**
     * Печатает PDF выбранной библиотекой, не закрепляя виртуальный поток HTTP-запроса.
     *
     * @param engineName вариант библиотеки, например {@code native-blocking}
     * @param orderId    номер заказа
     * @return байты PDF
     */
    public byte[] render(String engineName, String orderId) {
        throw new TaskNotSolvedException("03.8");
    }
}
