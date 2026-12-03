package io.github.akolpako.jobscrawler.domain.assertion;

import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import java.time.Instant;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.Assertions;

public final class SourceRefAssert extends AbstractAssert<SourceRefAssert, SourceRef> {

    private SourceRefAssert(SourceRef actual) {
        super(actual, SourceRefAssert.class);
    }

    public static SourceRefAssert assertThat(SourceRef actual) {
        return new SourceRefAssert(actual);
    }

    public SourceRefAssert wasLastSeenAt(Instant expected) {
        isNotNull();
        Assertions.assertThat(actual.lastSeenAt())
                .as("lastSeenAt of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    public SourceRefAssert wasTakenDownAt(Instant expected) {
        isNotNull();
        Assertions.assertThat(actual.goneAt()).as("goneAt of %s", subject()).isEqualTo(expected);
        return this;
    }

    public SourceRefAssert hasLogo(String expected) {
        isNotNull();
        Assertions.assertThat(actual.logoUrl()).as("logoUrl of %s", subject()).isEqualTo(expected);
        return this;
    }

    private String subject() {
        String self = "source " + actual.source() + " " + actual.externalId();
        return descriptionText().isEmpty() ? self : self + " (" + descriptionText() + ")";
    }
}
