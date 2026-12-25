package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.github.akolpako.jobscrawler.application.port.in.company.LinkCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.RecordSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.LegacyDocuments;
import org.junit.jupiter.api.Test;

class SchemaStepsTest {

    @Test
    void of_steps_endAtLatest() {
        assertThat(SchemaSteps.of(
                        mock(LegacyDocuments.class),
                        mock(LinkCompaniesUseCase.class),
                        mock(ManageCriteriaUseCase.class),
                        mock(RecordSpellingsUseCase.class)))
                .extracting(SchemaStep::number)
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17)
                .last()
                .isEqualTo(SchemaSteps.LATEST);
    }
}
