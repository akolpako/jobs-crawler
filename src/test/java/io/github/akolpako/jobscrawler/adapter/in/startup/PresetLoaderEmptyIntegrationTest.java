package io.github.akolpako.jobscrawler.adapter.in.startup;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = "JOBS_PRESET=")
@Import(EmbeddedMongoConfiguration.class)
class PresetLoaderEmptyIntegrationTest {

    @Autowired
    private SourceConfigRepository sources;

    @Autowired
    private SettingsRepository settings;

    @Autowired
    private CriteriaRepository criteria;

    @Autowired
    private PresetLoader loader;

    @BeforeEach
    void runLoaderOnEmptiedDatabase() {
        loader.run(new DefaultApplicationArguments());
    }

    @Test
    void run_emptyVariable_loadsNothing() {
        assertThat(settings.find()).isEmpty();
        assertThat(criteria.findActive()).isEmpty();
        assertThat(sources.findAll()).isEmpty();
    }
}
