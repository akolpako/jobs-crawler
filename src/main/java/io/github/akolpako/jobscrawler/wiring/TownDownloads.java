package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.port.in.place.RecognizeSpellingsUseCase;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Runs the downloads of the countries' towns in the background, and after each has the spellings that may have
 * waited for these towns looked up again. The recognition itself needs the towns, so it is asked for only then.
 */
record TownDownloads(Executor executor, Supplier<RecognizeSpellingsUseCase> spellings) {

    void run(Runnable download) {
        executor.execute(() -> {
            download.run();
            spellings.get().recognizeWaiting();
        });
    }
}
