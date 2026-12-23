package io.github.akolpako.jobscrawler.adapter.in.startup;

import io.github.akolpako.jobscrawler.application.port.in.place.RecognizeSpellingsUseCase;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Recognises the spellings of places that wait since an older version of the server, or since a stop between the
 * download of a country's towns and their recognition. It runs in the background: the start does not wait for it.
 */
@Component
@Order(PresetLoader.ORDER + 4)
class SpellingsAtStartup implements ApplicationRunner {

    private final RecognizeSpellingsUseCase spellings;
    private final Executor executor;

    SpellingsAtStartup(RecognizeSpellingsUseCase spellings, @Qualifier("applicationTaskExecutor") Executor executor) {
        this.spellings = spellings;
        this.executor = executor;
    }

    @Override
    public void run(ApplicationArguments args) {
        executor.execute(spellings::recognizeWaiting);
    }
}
