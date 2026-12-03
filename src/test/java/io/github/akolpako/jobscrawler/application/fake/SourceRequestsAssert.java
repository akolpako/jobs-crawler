package io.github.akolpako.jobscrawler.application.fake;

import java.time.Duration;
import java.util.List;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.Assertions;

/** Requests a {@link FakeVacancySource} received, in the order they were sent. */
public final class SourceRequestsAssert extends AbstractAssert<SourceRequestsAssert, FakeVacancySource> {

    private SourceRequestsAssert(FakeVacancySource actual) {
        super(actual, SourceRequestsAssert.class);
    }

    public static SourceRequestsAssert assertThat(FakeVacancySource actual) {
        return new SourceRequestsAssert(actual);
    }

    /** All requests in order, as the fake logs them: {@code "search java@Bern 0"}, {@code "text a1"}, {@code "open a1"}. */
    public SourceRequestsAssert hasRequests(String... expected) {
        isNotNull();
        Assertions.assertThat(actual.requests()).as("requests to %s", subject()).containsExactly(expected);
        return this;
    }

    public SourceRequestsAssert hasNoRequests() {
        isNotNull();
        Assertions.assertThat(actual.requests()).as("requests to %s", subject()).isEmpty();
        return this;
    }

    /** Searches in order, each as {@code <keywords>[@<location>] <page>}: {@code "java@Bern 1"}. */
    public SourceRequestsAssert hasSearched(String... expected) {
        isNotNull();
        Assertions.assertThat(requestsOfKind("search"))
                .as("searches on %s", subject())
                .containsExactly(expected);
        return this;
    }

    /** How far back each search looked, in the order of the searches. */
    public SourceRequestsAssert hasSearchPeriods(Duration... expected) {
        isNotNull();
        Assertions.assertThat(actual.searchPeriods())
                .as("search periods on %s", subject())
                .containsExactly(expected);
        return this;
    }

    /** External ids whose texts were asked for, in order. */
    public SourceRequestsAssert hasFetchedTexts(String... expected) {
        isNotNull();
        Assertions.assertThat(requestsOfKind("text"))
                .as("texts fetched from %s", subject())
                .containsExactly(expected);
        return this;
    }

    /** External ids asked whether they are still open, in order. */
    public SourceRequestsAssert hasCheckedOpen(String... expected) {
        isNotNull();
        Assertions.assertThat(requestsOfKind("open"))
                .as("open checks on %s", subject())
                .containsExactly(expected);
        return this;
    }

    private List<String> requestsOfKind(String kind) {
        String prefix = kind + " ";
        return actual.requests().stream()
                .filter(request -> request.startsWith(prefix))
                .map(request -> request.substring(prefix.length()))
                .toList();
    }

    private String subject() {
        String self = "source " + actual.id();
        return descriptionText().isEmpty() ? self : self + " (" + descriptionText() + ")";
    }
}
