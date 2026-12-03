package io.github.akolpako.jobscrawler.application.fake;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/** Keeps the submitted tasks until {@link #runAll()}, so a test sees a collection in progress. */
public final class QueuedExecutor implements Executor {

    private final List<Runnable> tasks = new ArrayList<>();

    @Override
    public void execute(Runnable task) {
        tasks.add(task);
    }

    public void runAll() {
        List<Runnable> pending = List.copyOf(tasks);
        tasks.clear();
        pending.forEach(Runnable::run);
    }
}
