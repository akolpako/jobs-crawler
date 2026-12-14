package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SourceRemovalTest {

    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final SourceRemoval removal =
            new SourceRemoval(sources, new SourceAdapters(List.of(new FakeVacancySource("jobsch"))), runs);

    private long version;

    @BeforeEach
    void oneSourceWithAnAdapterAndOneWithout() {
        sources.save(SourceConfigFixture.create().withId("jobsch").build());
        version = sources.save(SourceConfigFixture.create().withId("indeed").build())
                .version();
    }

    @Nested
    class Remove {

        @Test
        void remove_sourceWithoutAdapter_forgetsItsConfigOnly() {
            removal.remove("indeed", version);

            assertThat(sources.findAll()).extracting(SourceConfig::id).containsExactly("jobsch");
        }

        @Test
        void remove_runOfAnotherSourceRunning_removes() {
            runs.insert(RunFixture.collect().withSource("jobsch").build());

            removal.remove("indeed", version);

            assertThat(sources.findById("indeed")).isEmpty();
        }

        @Test
        void remove_itsRunsFinished_removes() {
            runs.insert(RunFixture.collect().withSource("indeed").succeeded().build());

            removal.remove("indeed", version);

            assertThat(sources.findById("indeed")).isEmpty();
        }

        @Test
        void remove_evaluationRunning_removes() {
            runs.insert(RunFixture.evaluation(RunStage.FILTER).build());

            removal.remove("indeed", version);

            assertThat(sources.findById("indeed")).isEmpty();
        }
    }

    @Nested
    class Refused {

        @Test
        void remove_unknownSource_isRefused() {
            assertThatThrownBy(() -> removal.remove("gone", 0))
                    .isInstanceOf(UnknownSourceException.class)
                    .hasMessage("Unknown source 'gone'");
        }

        @Test
        void remove_sourceWithAdapter_isRefused() {
            assertThatThrownBy(() -> removal.remove("jobsch", 0))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Source 'jobsch site' has an adapter in this server and cannot be removed:"
                            + " switch it off instead");
        }

        @Test
        void remove_itsRunRunning_isRefusedAndKeepsTheConfig() {
            runs.insert(RunFixture.collect().withSource("indeed").build());

            assertThatThrownBy(() -> removal.remove("indeed", version))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("A run of source 'indeed' is going: remove the source when it ends");
            assertThat(sources.findById("indeed")).isPresent();
        }

        @Test
        void remove_staleVersion_isRefusedAndKeepsTheConfig() {
            assertThatThrownBy(() -> removal.remove("indeed", version + 1))
                    .isInstanceOf(ConcurrentUpdateException.class);
            assertThat(sources.findById("indeed")).isPresent();
        }
    }
}
