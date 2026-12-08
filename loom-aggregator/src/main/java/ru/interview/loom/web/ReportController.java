package ru.interview.loom.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.interview.loom.model.ClientReport;
import ru.interview.loom.report.FutureReportService;
import ru.interview.loom.report.StructuredReportService;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.ScenarioOptions;
import ru.interview.loom.support.ThreadLog;

/**
 * Эндпоинты агрегатора.
 *
 * <ul>
 *   <li>{@code GET /api/report} — отчёт на {@code StructuredTaskScope};</li>
 *   <li>{@code GET /api/report-futures} — тот же отчёт на {@code Future} (для сравнения).</li>
 * </ul>
 * <p>{@code GET /api/rate} (задание 3) — в {@link RateController}.</p>
 * <p>Параметры сценария: {@code fail} и {@code slow} — какие сервисы упадут или будут тормозить.</p>
 */
@RestController
@RequestMapping("/api")
public class ReportController {

    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private final StructuredReportService structuredReportService;
    private final FutureReportService futureReportService;

    /**
     * Создаёт контроллер.
     *
     * @param structuredReportService сборка на {@code StructuredTaskScope}
     * @param futureReportService     сборка на {@code Future}
     */
    public ReportController(StructuredReportService structuredReportService,
                            FutureReportService futureReportService) {
        this.structuredReportService = structuredReportService;
        this.futureReportService = futureReportService;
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
        RequestClock clock = RequestClockAttribute.startClock(request);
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
        RequestClock clock = RequestClockAttribute.startClock(request);
        ThreadLog.info(log, clock, "GET /api/report-futures mode=" + mode + " fail=" + fail);
        return futureReportService.buildReport(ticker, currency, ScenarioOptions.parse(fail, slow),
                "leak".equals(mode));
    }
}
