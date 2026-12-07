package ru.interview.loom.support;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Сценарий запроса: какие внешние сервисы должны упасть или ответить медленно.
 *
 * <p>Задаётся параметрами {@code fail} и {@code slow} у {@code /api/report}, например
 * {@code ?fail=stock} или {@code ?slow=news}. Имена: {@code currency}, {@code stock},
 * {@code news} (все источники), имя источника ({@code reuters}, {@code bloomberg},
 * {@code interfax}), {@code crypto}.</p>
 *
 * @param failing сервисы, которые должны ответить ошибкой
 * @param slow    сервисы, которые должны ответить с задержкой {@code stub.slow-delay}
 */
public record ScenarioOptions(Set<String> failing, Set<String> slow) {

    /**
     * Сценарий без сбоев и задержек.
     */
    public static final ScenarioOptions NORMAL = new ScenarioOptions(Set.of(), Set.of());

    /**
     * Разбирает параметры запроса.
     *
     * @param fail список через запятую, например {@code "stock,reuters"}; может быть пустым
     * @param slow список через запятую; может быть пустым
     * @return сценарий
     */
    public static ScenarioOptions parse(String fail, String slow) {
        return new ScenarioOptions(toSet(fail), toSet(slow));
    }

    /**
     * Должен ли сервис упасть.
     *
     * <p>Для источника новостей учитывается и общее имя {@code news}.</p>
     *
     * @param service имя сервиса или источника
     * @return {@code true}, если заглушка должна вернуть ошибку
     */
    public boolean fails(String service) {
        return failing.contains(service) || (isNewsSource(service) && failing.contains("news"));
    }

    /**
     * Должен ли сервис ответить медленно.
     *
     * @param service имя сервиса или источника
     * @return {@code true}, если нужна задержка {@code stub.slow-delay}
     */
    public boolean isSlow(String service) {
        return slow.contains(service) || (isNewsSource(service) && slow.contains("news"));
    }

    /**
     * Отличает источник новостей от остальных сервисов.
     *
     * @param service имя
     * @return {@code true} для {@code reuters}, {@code bloomberg}, {@code interfax}
     */
    private static boolean isNewsSource(String service) {
        return Set.of("reuters", "bloomberg", "interfax").contains(service);
    }

    /**
     * Превращает строку через запятую в множество имён в нижнем регистре.
     *
     * @param csv строка, может быть {@code null}
     * @return неизменяемое множество
     */
    private static Set<String> toSet(String csv) {
        if (csv == null || csv.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }
}
