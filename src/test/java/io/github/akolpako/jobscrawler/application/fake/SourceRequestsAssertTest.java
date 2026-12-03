package io.github.akolpako.jobscrawler.application.fake;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SourceRequestsAssertTest {

    private final FakeVacancySource jobsch = new FakeVacancySource("jobsch").withText("a1", "Java.");

    @BeforeEach
    void searchFetchAndCheck() {
        jobsch.search(new SearchQuery("java", "Bern"), Duration.ofDays(1), 0);
        jobsch.fetchText("a1");
        jobsch.isOpen("a2");
    }

    @Test
    void hasRequests_sameInOrder_passes() {
        SourceRequestsAssert.assertThat(jobsch).hasRequests("search java@Bern 0", "text a1", "open a2");
    }

    @Test
    void hasRequests_otherOrder_failsNamingTheSource() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() ->
                        SourceRequestsAssert.assertThat(jobsch).hasRequests("text a1", "search java@Bern 0", "open a2"))
                .withMessageContaining("requests to source jobsch");
    }

    @Test
    void hasNoRequests_afterRequests_fails() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> SourceRequestsAssert.assertThat(jobsch).hasNoRequests())
                .withMessageContaining("requests to source jobsch");
    }

    @Test
    void hasSearched_onlySearches_passes() {
        SourceRequestsAssert.assertThat(jobsch).hasSearched("java@Bern 0");
    }

    @Test
    void hasSearched_requestOfOtherKind_fails() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> SourceRequestsAssert.assertThat(jobsch).hasSearched("java@Bern 0", "a1"))
                .withMessageContaining("searches on source jobsch");
    }

    @Test
    void hasFetchedTexts_onlyTexts_passes() {
        SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts("a1");
    }

    @Test
    void hasCheckedOpen_otherId_fails() {
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> SourceRequestsAssert.assertThat(jobsch).hasCheckedOpen("a1"))
                .withMessageContaining("open checks on source jobsch");
    }
}
