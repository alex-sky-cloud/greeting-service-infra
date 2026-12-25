package com.example.pinninglab.thirdparty.pdf;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Движок PDF на Java, который пишет файл с гарантией записи на диск.
 *
 * <p>Почему планировщик добавляет запасной carrier:
 * <ul>
 *     <li>файл открыт в режиме {@code "rws"}: каждый {@code write} ждёт, пока ОС запишет данные на диск;</li>
 *     <li>{@code RandomAccessFile.write} в таком режиме вызывает внутри JDK {@code Blocker.begin()};</li>
 *     <li>планировщик на время записи добавляет запасной carrier.</li>
 * </ul>
 *
 * <p>На {@link NativeBlockingPdfEngine} запасной carrier не появляется: C-функция {@code Blocker.begin()} не вызывает.
 */
public final class SyncWritePdfEngine implements PdfEngine {

    /** Сколько миллисекунд писать страницы, чтобы время совпало с другими движками. */
    private static final long WRITE_MILLIS = 200;

    /** Размер одной страницы, которую метод {@link #writePages(Path)} пишет в файл. */
    private static final int PAGE_BYTES = 4096;

    /**
     * Печатает PDF-счёт и пишет его во временный файл в режиме {@code "rws"}.
     *
     * <p>Порядок:
     * <ul>
     *     <li>метод собирает байты PDF в памяти;</li>
     *     <li>создаёт временный файл;</li>
     *     <li>{@link #writePages} пишет страницы, пока не пройдёт {@link #WRITE_MILLIS};</li>
     *     <li>файл удаляется даже если запись не удалась.</li>
     * </ul>
     *
     * @param orderId номер заказа, например {@code order-7}
     * @return байты PDF
     */
    @Override
    public byte[] render(String orderId) {
        byte[] pdf = ("%PDF sync-write " + orderId).getBytes(StandardCharsets.UTF_8);

        try {
            Path file = Files.createTempFile("invoice-" + orderId + "-", ".pdf");

            try {
                writePages(file);
            } finally {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("PDF не сохранён: " + orderId, e);
        }

        return pdf;
    }

    /**
     * Пишет страницы в файл, пока не пройдёт {@link #WRITE_MILLIS} миллисекунд.
     *
     * <p>Режим {@code "rws"} заставляет каждый {@code write} дождаться диска.
     *
     * @param file временный файл счёта
     * @throws IOException если запись на диск не удалась
     */
    private void writePages(Path file) throws IOException {
        byte[] page = new byte[PAGE_BYTES];

        long deadline = System.nanoTime() + WRITE_MILLIS * 1_000_000;

        // "rws" — каждый write ждёт диск. JDK внутри вызывает Blocker.begin().
        try (RandomAccessFile output = new RandomAccessFile(file.toFile(), "rws")) {
            while (System.nanoTime() < deadline) {
                output.write(page);
            }
        }
    }
}
