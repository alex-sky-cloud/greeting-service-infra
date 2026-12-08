package ru.interview.loom.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.interview.loom.model.CurrencyRate;
import ru.interview.loom.report.MirrorRateService;
import ru.interview.loom.support.RequestClock;
import ru.interview.loom.support.ScenarioOptions;
import ru.interview.loom.support.ThreadLog;

/**
 * Эндпоинт курса валют: {@code GET /api/rate} — курс от самого быстрого зеркала (задание 3).
 *
 * <p>Параметр сценария {@code failMirror} — какие зеркала упадут.</p>
 */
@RestController
@RequestMapping("/api")
public class RateController {

    // Категория лога — ReportController: строки в консоли те же, что до выделения класса
    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private final MirrorRateService mirrorRateService;

    /**
     * Создаёт контроллер.
     *
     * @param mirrorRateService курс от зеркал
     */
    public RateController(MirrorRateService mirrorRateService) {
        this.mirrorRateService = mirrorRateService;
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
        RequestClock clock = RequestClockAttribute.startClock(request);
        ThreadLog.info(log, clock, "GET /api/rate currency=" + currency + " failMirror=" + failMirror);
        return mirrorRateService.fastestRate(currency, ScenarioOptions.parse(failMirror, "").failing());
    }
}
