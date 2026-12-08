package ru.interview.loom.lessons.lesson06;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Тест задания урока 6. Пока класс {@link NestedUserBindings} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson06NestedBindingsExerciseTest {

    private final NestedUserBindings bindings = new NestedUserBindings(new UserContext());

    @Test
    void nestedBindingIsRestoredAfterInnerScope() throws Exception {
        assertThat(bindings.nestedBindings("alice", "bob")).containsExactly("alice", "bob", "alice");
    }
}
