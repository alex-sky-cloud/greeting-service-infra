package com.example.pinninglab.report;

import com.example.pinninglab.thirdparty.pdf.JavaPdfEngine;
import com.example.pinninglab.thirdparty.pdf.NativeBlockingPdfEngine;
import com.example.pinninglab.thirdparty.pdf.NativeCallbackPdfEngine;
import com.example.pinninglab.thirdparty.pdf.PdfEngine;
import com.example.pinninglab.thirdparty.pdf.SyncWritePdfEngine;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Set;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Четыре варианта сторонней библиотеки PDF по имени из URL.
 *
 * <p>Какой вариант что делает:
 * <ul>
 *     <li>{@code java} — библиотека целиком на Java, pinning нет;</li>
 *     <li>{@code native-callback} — C-код вызывает Java callback, который ждёт: JFR пишет {@code jdk.VirtualThreadPinned};</li>
 *     <li>{@code native-blocking} — C-код сам ждёт системным вызовом: события JFR нет, carrier занят;</li>
 *     <li>{@code sync-write} — Java-код пишет файл в режиме {@code "rws"}, и планировщик добавляет carrier.</li>
 * </ul>
 *
 * <p>В рабочем проекте библиотека одна. Четыре варианта нужны, чтобы сравнить их на одном запуске JFR.
 */
@Component
public class PdfEngines {

    /** Имя из URL → реализация {@link PdfEngine}. */
    private final Map<String, PdfEngine> enginesByName = Map.of(
            "java", new JavaPdfEngine(),
            "native-callback", new NativeCallbackPdfEngine(),
            "native-blocking", new NativeBlockingPdfEngine(),
            "sync-write", new SyncWritePdfEngine());

    /**
     * Возвращает движок PDF по имени из пути {@code /reports/{engine}/...}.
     *
     * @param name имя, например {@code native-callback}
     * @return движок с этим именем
     * @throws ResponseStatusException HTTP 404, если имя неизвестно
     */
    public PdfEngine byName(String name) {
        PdfEngine engine = enginesByName.get(name);
        if (engine == null) {
            throw new ResponseStatusException(NOT_FOUND, "неизвестная библиотека: " + name + ", есть " + names());
        }
        return engine;
    }

    /**
     * Возвращает имена всех вариантов движка.
     *
     * @return набор имён, которые принимает {@link #byName(String)}
     */
    public Set<String> names() {
        return enginesByName.keySet();
    }
}
