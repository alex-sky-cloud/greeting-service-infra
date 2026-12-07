package ru.interview.loom;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import ru.interview.loom.support.ScenarioOptions;

/**
 * Модульные тесты разбора сценария из параметров запроса.
 */
class ScenarioOptionsTest {

    /**
     * Общее имя {@code news} включает каждый источник новостей, но не другие сервисы.
     */
    @Test
    void newsCoversEverySource() {
        ScenarioOptions scenario = ScenarioOptions.parse(" News , stock", "");

        assertThat(scenario.fails("reuters")).isTrue();
        assertThat(scenario.fails("stock")).isTrue();
        assertThat(scenario.fails("currency")).isFalse();
        assertThat(scenario.isSlow("reuters")).isFalse();
    }
}
