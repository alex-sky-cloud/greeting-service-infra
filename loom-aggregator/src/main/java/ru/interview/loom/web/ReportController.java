package ru.interview.loom.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.interview.loom.model.ClientReport;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.report.FutureReportService;
import ru.interview.loom.report.MirrorRateService;
import ru.interview.loom.report.StructuredReportService;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.ScenarioOptions;
import ru.interview.loom.support.ThreadLog;

/**
 * Эндпоинты агрегатора.
 *
 * <ul>
 *   <li>{@code GET /api/report} — отчёт на {@code StructuredTaskScope};</li>
 *   <li>{@code GET /api/report-futures} — тот же отчёт на {@code Future} (для сравнения);</li>
 *   <li>{@code GET /api/rate} — курс от самого быстрого зеркала (задание 3).</li>
 * </ul>
 * <p>Параметры сценария: {@code fail} и {@code slow} — какие сервисы упадут или будут тормозить.</p>
 */
@RestController
@RequestMapping("/api")
public class ReportController {

    /**
     * Атрибут запроса с моментом начала обработки: по нему обработчик ошибок считает время.
     */
    public static final String CLOCK_ATTRIBUTE = "requestClock";

    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private final StructuredReportService structuredReportService;
    private final FutureReportService futureReportService;
    private final MirrorRateService mirrorRateService;

    /**
     * Создаёт контроллер.
     *
     * @param structuredReportService сборка на {@code StructuredTaskScope}
     * @param futureReportService     сборка на {@code Future}
     * @param mirrorRateService       курс от зеркал
     */
    public ReportController(StructuredReportService structuredReportService,
                            FutureReportService futureReportService,
                            MirrorRateService mirrorRateService) {
        this.structuredReportService = structuredReportService;
        this.futureReportService = futureReportService;
        this.mirrorRateService = mirrorRateService;
    }

    /**
     * Отчёт на {@code StructuredTaskScope}.
     *
     * @param ticker   тикер, по умолчанию {@code AAPL}
     * @param currency валюта клиента, по умолчанию {@code BYN}
     * @param fail     какие сервисы должны упасть, например {@code stock}
     * @param slow     какие сервисы должны тормозить, например {@code news}
     * @param request  HTTP-запрос (для атрибута со временем начала)
     * @return отчёт
     * @throws InterruptedException если прервали поток-обработчик
     */
    @GetMapping("/report")
    public ClientReport report(@RequestParam(defaultValue = "AAPL") String ticker,
                               @RequestParam(defaultValue = "BYN") String currency,
                               @RequestParam(defaultValue = "") String fail,
                               @RequestParam(defaultValue = "") String slow,
                               HttpServletRequest request) throws InterruptedException {
        RequestClock clock = startClock(request);
        // С spring.threads.virtual.enabled=true здесь виртуальный поток tomcat-handler-N
        ThreadLog.info(log, clock, "GET /api/report ticker=" + ticker + " fail=" + fail + " slow=" + slow);
        return structuredReportService.buildReport(ticker, currency, ScenarioOptions.parse(fail, slow));
    }

    /**
     * Отчёт на {@code Future} — для сравнения со structured concurrency.
     *
     * @param ticker   тикер
     * @param currency валюта клиента
     * @param fail     какие сервисы должны упасть
     * @param slow     какие сервисы должны тормозить
     * @param mode     {@code wait} — ждать все задачи при закрытии executor; {@code leak} — не ждать
     * @param request  HTTP-запрос
     * @return отчёт
     * @throws InterruptedException если прервали поток-обработчик
     */
    @GetMapping("/report-futures")
    public ClientReport reportWithFutures(@RequestParam(defaultValue = "AAPL") String ticker,
                                          @RequestParam(defaultValue = "BYN") String currency,
                                          @RequestParam(defaultValue = "") String fail,
                                          @RequestParam(defaultValue = "") String slow,
                                          @RequestParam(defaultValue = "wait") String mode,
                                          HttpServletRequest request) throws InterruptedException {
        RequestClock clock = startClock(request);
        ThreadLog.info(log, clock, "GET /api/report-futures mode=" + mode + " fail=" + fail);
        return futureReportService.buildReport(ticker, currency, ScenarioOptions.parse(fail, slow),
                "leak".equals(mode));
    }

    /**
     * Курс валюты от самого быстрого зеркала (задание 3).
     *
     * @param currency   код валюты
     * @param failMirror какие зеркала должны упасть, например {@code mirror-b}
     * @param request    HTTP-запрос
     * @return курс
     * @throws InterruptedException если прервали поток-обработчик
     */
    @GetMapping("/rate")
    public CurrencyRate rate(@RequestParam(defaultValue = "BYN") String currency,
                             @RequestParam(defaultValue = "") String failMirror,
                             HttpServletRequest request) throws InterruptedException {
        RequestClock clock = startClock(request);
        ThreadLog.info(log, clock, "GET /api/rate currency=" + currency + " failMirror=" + failMirror);
        return mirrorRateService.fastestRate(currency, ScenarioOptions.parse(failMirror, "").failing());
    }

    /**
     * Запускает секундомер и кладёт его в атрибут запроса.
     *
     * @param request HTTP-запрос
     * @return секундомер
     */
    private static RequestClock startClock(HttpServletRequest request) {
        RequestClock clock = RequestClock.start();
        request.setAttribute(CLOCK_ATTRIBUTE, clock);
        return clock;
    }
}
