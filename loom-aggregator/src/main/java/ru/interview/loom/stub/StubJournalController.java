package ru.interview.loom.stub;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Чтение журнала заглушек: {@code GET /stub/journal?requestId=...} (для проверки задания 5).
 *
 * <p>Отдельно от {@link StubController}: тот изображает внешние сервисы, а этот отдаёт
 * служебные данные о том, как их вызывали.</p>
 */
@RestController
@RequestMapping("/stub")
public class StubJournalController {

    private final StubJournal journal;

    /**
     * Создаёт контроллер.
     *
     * @param journal журнал входящих запросов
     */
    public StubJournalController(StubJournal journal) {
        this.journal = journal;
    }

    /**
     * Записи журнала по идентификатору запроса (для проверки задания 5).
     *
     * @param requestId идентификатор
     * @return список вызовов заглушек с этим идентификатором
     */
    @GetMapping("/journal")
    public List<StubJournal.Entry> journal(@RequestParam String requestId) {
        return journal.findByRequestId(requestId);
    }
}
