package ru.interview.loom.report;

import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Component;
import ru.interview.loom.model.ClientReport;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.model.NewsItem;
import ru.interview.loom.model.StockQuote;
import ru.interview.loom.support.RequestClock;

/**
 * Собирает {@link ClientReport} из результатов подзадач.
 *
 * <p>Здесь видно, как из своих record-типов достаются поля: цена берётся из
 * {@link StockQuote#priceUsd()}, курс — из {@link CurrencyRate#rate()}.</p>
 */
@Component
public class ReportAssembler {

    /**
     * Создаёт сборщик; Spring вызывает конструктор сам.
     */
    public ReportAssembler() {
    }

    /**
     * Собирает отчёт.
     *
     * @param quote  котировка (результат подзадачи биржи)
     * @param rate   курс (результат подзадачи курса валют)
     * @param news   новости (результат подзадачи новостей)
     * @param mode   способ сборки для поля {@code mode}
     * @param clock  секундомер запроса
     * @param handlerThread  описание потока-обработчика запроса
     * @param handlerVirtual виртуальный ли поток-обработчик
     * @return отчёт для клиента
     */
    public ClientReport assemble(StockQuote quote, CurrencyRate rate, List<NewsItem> news, String mode,
                                 RequestClock clock, String handlerThread, boolean handlerVirtual) {
        return new ClientReport(
                quote.ticker(),
                quote.priceUsd(),
                rate.currency(),
                rate.rate(),
                quote.priceUsd().multiply(rate.rate()).setScale(2, RoundingMode.HALF_UP),
                news,
                mode,
                clock.elapsedMs(),
                handlerThread,
                handlerVirtual);
    }
}
