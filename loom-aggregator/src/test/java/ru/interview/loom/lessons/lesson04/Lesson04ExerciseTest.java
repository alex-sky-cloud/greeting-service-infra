package ru.interview.loom.lessons.lesson04;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import ru.interview.loom.lessons.ConcurrencyMeter;
import ru.interview.loom.lessons.VirtualThreadAudit;

/**
 * Тест задания урока 4. Пока класс {@link LimitedRunner} не написан, тест падает.
 */
@Tag("exercise")
@Timeout(60)
class Lesson04ExerciseTest {

    private final LimitedRunner runner = new LimitedRunner();

    @Test
    void neverRunsMoreThanLimitTasksAtOnce() throws InterruptedException {
        ConcurrencyMeter meter = new ConcurrencyMeter();
        List<Runnable> tasks = new ArrayList<>();
        for (int index = 0; index < 40; index++) {
            tasks.add(meter.task(Duration.ofMillis(30)));
        }

        runner.runAll(tasks, 4);

        assertThat(meter.completed()).isEqualTo(40);
        assertThat(meter.maxRunning()).isLessThanOrEqualTo(4);
    }

    @Test
    void stillRunsTasksInParallelUpToLimit() throws InterruptedException {
        ConcurrencyMeter meter = new ConcurrencyMeter();
        List<Runnable> tasks = new ArrayList<>();
        for (int index = 0; index < 40; index++) {
            tasks.add(meter.task(Duration.ofMillis(30)));
        }

        runner.runAll(tasks, 4);

        assertThat(meter.maxRunning()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void tasksRunInVirtualThreads() throws InterruptedException {
        ConcurrencyMeter meter = new ConcurrencyMeter();
        VirtualThreadAudit audit = new VirtualThreadAudit();

        runner.runAll(List.of(
                audit.audited(meter.task(Duration.ofMillis(10))),
                audit.audited(meter.task(Duration.ofMillis(10)))), 2);

        assertThat(meter.completed()).isEqualTo(2);
        assertThat(audit.allTasksWereVirtual()).isTrue();
    }

    @Test
    @Timeout(10)
    void failingTaskDoesNotBlockOthers() throws InterruptedException {
        AtomicInteger executed = new AtomicInteger();
        Runnable failing = () -> {
            executed.incrementAndGet();
            throw new IllegalStateException("задача упала");
        };
        Runnable normal = executed::incrementAndGet;

        // При лимите 1 остальные задачи зависнут, если разрешение не вернулось после ошибки
        runner.runAll(List.of(failing, normal, normal), 1);

        assertThat(executed.get()).isEqualTo(3);
    }

    @Test
    void emptyListFinishesImmediately() throws InterruptedException {
        runner.runAll(List.of(), 3);
    }
}
