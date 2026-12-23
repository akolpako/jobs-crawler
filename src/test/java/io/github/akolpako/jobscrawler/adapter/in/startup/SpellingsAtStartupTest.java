package io.github.akolpako.jobscrawler.adapter.in.startup;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

class SpellingsAtStartupTest {

    private final List<String> calls = new ArrayList<>();
    private final List<Runnable> background = new ArrayList<>();
    private final SpellingsAtStartup startup = new SpellingsAtStartup(() -> calls.add("recognized"), background::add);

    @Test
    void run_start_doesNotWaitForTheRecognition() {
        startup.run(new DefaultApplicationArguments());

        assertThat(calls).isEmpty();
        assertThat(background).hasSize(1);
    }

    @Test
    void run_backgroundTask_recognizesTheWaitingSpellings() {
        startup.run(new DefaultApplicationArguments());

        background.forEach(Runnable::run);

        assertThat(calls).containsExactly("recognized");
    }
}
