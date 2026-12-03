package io.github.akolpako.jobscrawler.adapter.in.startup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.list;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = "jobs.preset=presets/example")
@Import(EmbeddedMongoConfiguration.class)
class PresetLoaderIntegrationTest {

    @Autowired
    private SourceConfigRepository sources;

    @Autowired
    private SettingsRepository settings;

    @Autowired
    private CriteriaRepository criteria;

    @Autowired
    private PresetLoader loader;

    @BeforeEach
    void loadPresetAgainIntoEmptiedDatabase() {
        loader.run(new DefaultApplicationArguments());
    }

    @Test
    void run_emptyDatabase_loadsPresetKeywords() {
        assertThat(sources.findById("jobsch"))
                .get()
                .extracting(SourceConfig::keywords)
                .asInstanceOf(list(String.class))
                .containsExactly("java", "spring boot");
    }

    @Test
    void run_emptyDatabase_leavesEverySourceOff() {
        assertThat(sources.findAll()).isNotEmpty().noneMatch(SourceConfig::enabled);
    }

    @Test
    void run_emptyDatabase_loadsPresetTitleWords() {
        assertThat(settings.find())
                .get()
                .satisfies(loaded -> assertThat(loaded.titleRules().overrides()).containsExactly("java"))
                .satisfies(loaded -> assertThat(loaded.titleRules().fail()).contains("junior", "c++", ".net"));
    }

    @Test
    void run_emptyDatabase_loadsPresetCriteriaAsFirstVersion() {
        assertThat(criteria.findActive())
                .get()
                .satisfies(active -> assertThat(active.version()).isEqualTo(1))
                .satisfies(active -> assertThat(active.criteria().plus())
                        .extracting(Rule::weight)
                        .containsExactly(2, 3, 1, 1, 2));
    }
}
