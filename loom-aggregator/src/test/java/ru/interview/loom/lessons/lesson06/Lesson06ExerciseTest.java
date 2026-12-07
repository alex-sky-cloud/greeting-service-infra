package ru.interview.loom.lessons.lesson06;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 6. Пока класс {@link UserContext} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson06ExerciseTest {

    private final UserContext context = new UserContext();

    @Test
    void userIsAnonymousOutsideOfBinding() {
        assertThat(context.currentUser()).isEqualTo("anonymous");
    }

    @Test
    void actionSeesBoundUserAndReturnsResult() throws Exception {
        String result = context.callAs("alice", () -> "привет, " + context.currentUser());

        assertThat(result).isEqualTo("привет, alice");
        assertThat(context.currentUser()).isEqualTo("anonymous");
    }

    @Test
    void exceptionFromActionReachesCaller() {
        assertThatThrownBy(() -> context.callAs("alice", () -> {
            throw new IOException("сбой");
        })).isInstanceOf(IOException.class).hasMessage("сбой");
    }

    @Test
    void nestedBindingIsRestoredAfterInnerScope() throws Exception {
        assertThat(context.nestedBindings("alice", "bob")).containsExactly("alice", "bob", "alice");
    }

    @Test
    void everyVirtualThreadSeesItsOwnUser() throws InterruptedException {
        List<String> userIds = new ArrayList<>();
        for (int index = 0; index < 100; index++) {
            userIds.add("user-" + index);
        }

        assertThat(context.usersSeenByVirtualThreads(userIds)).containsExactlyElementsOf(userIds);
    }

    @Test
    void classUsesScopedValueNotThreadLocal() {
        boolean hasScopedValue = Arrays.stream(UserContext.class.getDeclaredFields())
                .anyMatch(field -> field.getType() == ScopedValue.class);
        boolean hasThreadLocal = Arrays.stream(UserContext.class.getDeclaredFields())
                .anyMatch(field -> ThreadLocal.class.isAssignableFrom(field.getType()));

        assertThat(hasScopedValue).as("в классе нужно поле ScopedValue").isTrue();
        assertThat(hasThreadLocal).as("ThreadLocal не нужен").isFalse();
    }
}
