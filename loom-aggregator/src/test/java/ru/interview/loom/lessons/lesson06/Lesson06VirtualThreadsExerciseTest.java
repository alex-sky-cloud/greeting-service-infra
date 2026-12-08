package ru.interview.loom.lessons.lesson06;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 6. Пока класс {@link VirtualThreadUserProbe} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson06VirtualThreadsExerciseTest {

    private final VirtualThreadUserProbe probe = new VirtualThreadUserProbe(new UserContext());

    @Test
    void everyVirtualThreadSeesItsOwnUser() throws InterruptedException {
        List<String> userIds = new ArrayList<>();
        for (int index = 0; index < 100; index++) {
            userIds.add("user-" + index);
        }

        assertThat(probe.usersSeenByVirtualThreads(userIds)).containsExactlyElementsOf(userIds);
    }
}
