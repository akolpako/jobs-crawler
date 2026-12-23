package io.github.akolpako.jobscrawler.wiring;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TownDownloadsTest {

    private final List<String> calls = new ArrayList<>();
    private final QueuedExecutor executor = new QueuedExecutor();
    private final TownDownloads downloads = new TownDownloads(executor, () -> () -> calls.add("recognized"));

    @Test
    void run_download_doesNotHoldTheCaller() {
        downloads.run(() -> calls.add("downloaded"));

        assertThat(calls).isEmpty();
    }

    @Test
    void run_downloadEnded_recognizesTheWaitingSpellings() {
        downloads.run(() -> calls.add("downloaded"));

        executor.runAll();

        assertThat(calls).containsExactly("downloaded", "recognized");
    }
}
