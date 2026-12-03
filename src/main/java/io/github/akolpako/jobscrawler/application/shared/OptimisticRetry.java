package io.github.akolpako.jobscrawler.application.shared;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import java.util.function.Supplier;

/**
 * Repeats a read-change-write that lost to a concurrent write. The action reads what it changes itself, so
 * every attempt starts from the stored state. Attempts follow one another without a pause: conflicts are rare and
 * short.
 */
public final class OptimisticRetry {

    static final int ATTEMPTS = 3;

    private OptimisticRetry() {}

    /**
     * @throws ConcurrentUpdateException when the last attempt lost too
     */
    public static <T> T call(Supplier<T> action) {
        for (int attempt = 1; ; attempt++) {
            try {
                return action.get();
            } catch (ConcurrentUpdateException e) {
                if (attempt == ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    public static void run(Runnable action) {
        call(() -> {
            action.run();
            return null;
        });
    }
}
