package io.github.akolpako.jobscrawler.adapter.out.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeAnswerLog;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.collect.SiteAnswer;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;

/**
 * What every source adapter does, checked on saved answers of its site without network. The test of each adapter
 * extends it and says how its site answers; its own tests then cover what is particular to the site.
 * A new site needs its adapter and such a test, nothing else (docs/architecture.md, "Adding a site").
 */
public abstract class VacancySourceContract {

    /** The clock the adapter under test is built with: a {@code Retry-After} in seconds counts from it. */
    protected static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-21T21:10:00Z"), ZoneOffset.UTC);

    /** What the sessions of the adapter under test report. */
    protected final FakeAnswerLog heard = new FakeAnswerLog();

    /** The adapter under test, bound to the stubbed site. */
    protected abstract VacancySource adapter();

    /** Makes the site answer the next search with a saved page holding at least one card; returns that search. */
    protected abstract SearchQuery givenSearchWithCards();

    /** Makes the site answer the next request for a vacancy page as an open vacancy; returns its external id. */
    protected abstract String givenOpenVacancy();

    /** Makes the site answer the next request for a vacancy page as taken down; returns its external id. */
    protected abstract String givenTakenDownVacancy();

    /** Makes the site refuse the next search as it refuses automated access; returns that search. */
    protected abstract SearchQuery givenSearchBlocked();

    /**
     * Makes the site refuse the next search as {@link #givenSearchBlocked}, with the header {@code Retry-After} set to
     * {@code retryAfter}; returns that search.
     */
    protected abstract SearchQuery givenSearchBlockedWithRetryAfter(String retryAfter);

    /** Makes the site refuse the next request for a vacancy page as it refuses automated access; returns its id. */
    protected abstract String givenVacancyBlocked();

    /**
     * The site answers the first page of the returned search with 200 in a shape the adapter does not know: a page
     * of another layout, a body without the field that tells an empty result from a broken one.
     */
    protected abstract SearchQuery givenSearchOfUnknownShape();

    /** A town in the country of the site, spelled as the site's searches take it. */
    protected abstract String townOfTheSite();

    /**
     * Makes the site answer a search of {@code java} in {@link #townOfTheSite()}, first page of the last day, with a
     * saved page holding a card in that town; returns the address that search was sent to before locations were
     * linked to places, written out.
     */
    protected abstract URI givenSearchOfJavaInTownOfTheSite();

    /** What the adapter's requests were sent with, recorded by {@link SentRequests} on the adapter's client. */
    protected abstract SentRequests sentRequests();

    /** The {@code Accept} and {@code User-Agent} the site is asked with. */
    protected abstract Map<String, String> expectedHeaders();

    /**
     * The page of the site's terms of use the adapter declares.
     *
     * @return empty when the adapter declares none
     */
    protected abstract Optional<URI> expectedTermsUrl();

    @Test
    void search_sendsHeadersOfTheSite() {
        SearchQuery query = givenSearchWithCards();

        adapter().search(query, Duration.ofDays(1), 0);

        assertThat(sentRequests().headers())
                .singleElement()
                .extracting(HttpHeaders::toSingleValueMap, InstanceOfAssertFactories.map(String.class, String.class))
                .containsAllEntriesOf(expectedHeaders());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "place-of-the-town")
    void search_locationLinkedToAPlaceOrNot_sendsTheAddressOfItsQuery(@Nullable String placeId) {
        URI before = givenSearchOfJavaInTownOfTheSite();
        SearchQuery query = SourceConfigFixture.create()
                .withKeywords("java")
                .withLocations(new SourceLocation(townOfTheSite(), placeId))
                .build()
                .searches()
                .getFirst();

        SearchPage page = adapter().search(query, Duration.ofDays(1), 0);

        assertThat(sentRequests().uris()).containsExactly(before);
        assertThat(page.cards()).isNotEmpty();
    }

    @Test
    void fetchText_sendsHeadersOfTheSite() {
        String id = givenOpenVacancy();

        adapter().fetchText(id);

        assertThat(sentRequests().headers())
                .singleElement()
                .extracting(HttpHeaders::toSingleValueMap, InstanceOfAssertFactories.map(String.class, String.class))
                .containsAllEntriesOf(expectedHeaders());
    }

    @Test
    void defaultConfig_isOffWithItsOwnIdAndUnsaved() {
        SourceConfig config = adapter().defaultConfig();

        assertThat(config)
                .extracting(SourceConfig::id, SourceConfig::enabled, SourceConfig::version)
                .containsExactly(adapter().id(), false, null);
    }

    @Test
    void badge_isDeclared() {
        assertThat(adapter().badge()).isNotNull();
    }

    @Test
    void termsUrl_isTheSiteTermsPage() {
        assertThat(adapter().termsUrl()).isEqualTo(expectedTermsUrl());
    }

    @Test
    void locationRefusal_townOfTheSite_isEmpty() {
        assertThat(adapter().locationRefusal(townOfTheSite())).isEmpty();
    }

    @Test
    void search_savedPage_returnsCardsOfThisSource() {
        SearchQuery query = givenSearchWithCards();

        SearchPage page = adapter().search(query, Duration.ofDays(1), 0);

        assertThat(page.cards()).isNotEmpty().allSatisfy(card -> {
            assertThat(card.source()).isEqualTo(adapter().id());
            assertThat(card.externalId()).isNotBlank();
            assertThat(card.url()).startsWith("https://");
        });
    }

    @Test
    void search_cardIds_areUniqueOnAPage() {
        SearchQuery query = givenSearchWithCards();

        SearchPage page = adapter().search(query, Duration.ofDays(1), 0);

        assertThat(page.cards()).extracting(VacancyCard::externalId).doesNotHaveDuplicates();
    }

    @Test
    void fetchText_openVacancy_returnsPlainText() {
        String id = givenOpenVacancy();

        String text = adapter().fetchText(id).text();

        assertThat(text).isNotBlank().doesNotContain("<p>", "<div", "<br");
    }

    @Test
    void fetchText_takenDownVacancy_throwsVacancyNotFound() {
        String id = givenTakenDownVacancy();

        assertThatThrownBy(() -> adapter().fetchText(id)).isInstanceOf(VacancyNotFoundException.class);
    }

    @Test
    void isOpen_openVacancy_returnsTrue() {
        String id = givenOpenVacancy();

        assertThat(adapter().isOpen(id)).isTrue();
    }

    @Test
    void isOpen_takenDownVacancy_returnsFalse() {
        String id = givenTakenDownVacancy();

        assertThat(adapter().isOpen(id)).isFalse();
    }

    @Test
    void search_blocked_throwsSourceBlocked() {
        SearchQuery query = givenSearchBlocked();

        assertThatThrownBy(() -> adapter().search(query, Duration.ofDays(1), 0))
                .isInstanceOf(SourceBlockedException.class);
    }

    @Test
    void search_blockedWithoutRetryAfter_namesNoMoment() {
        SearchQuery query = givenSearchBlocked();

        assertThatThrownBy(() -> adapter().search(query, Duration.ofDays(1), 0))
                .asInstanceOf(InstanceOfAssertFactories.type(SourceBlockedException.class))
                .extracting(SourceBlockedException::retryAfter)
                .isNull();
    }

    static Stream<Arguments> retryAfterHeaders() {
        return Stream.of(
                Arguments.of("3600", Instant.parse("2026-11-21T22:10:00Z")),
                Arguments.of("Sun, 22 Nov 2026 03:10:00 GMT", Instant.parse("2026-11-22T03:10:00Z")),
                Arguments.of("in a while", null));
    }

    @ParameterizedTest
    @MethodSource("retryAfterHeaders")
    void search_blockedWithRetryAfter_namesTheMomentItSays(String header, @Nullable Instant expected) {
        SearchQuery query = givenSearchBlockedWithRetryAfter(header);

        assertThatThrownBy(() -> adapter().search(query, Duration.ofDays(1), 0))
                .asInstanceOf(InstanceOfAssertFactories.type(SourceBlockedException.class))
                .extracting(SourceBlockedException::retryAfter)
                .isEqualTo(expected);
    }

    @Test
    void session_search_reportsItsAnswerOnce() {
        SearchQuery query = givenSearchWithCards();

        adapter().session(heard).search(query, Duration.ofDays(1), 0);

        assertThat(heard.answers()).extracting(SiteAnswer::status).containsExactly(200);
    }

    @Test
    void session_fetchText_reportsItsAnswerOnce() {
        String id = givenOpenVacancy();

        adapter().session(heard).fetchText(id);

        assertThat(heard.answers()).extracting(SiteAnswer::status).containsExactly(200);
    }

    @Test
    void session_isOpen_reportsItsAnswerOnce() {
        String id = givenOpenVacancy();

        adapter().session(heard).isOpen(id);

        assertThat(heard.answers()).extracting(SiteAnswer::status).containsExactly(200);
    }

    @Test
    void session_blocked_reportsStatusAndRetryAfterAsWritten() {
        SearchQuery query = givenSearchBlockedWithRetryAfter("3600");

        assertThatThrownBy(() -> adapter().session(heard).search(query, Duration.ofDays(1), 0))
                .isInstanceOf(SourceBlockedException.class);

        assertThat(heard.answers())
                .singleElement()
                .extracting(SiteAnswer::status, SiteAnswer::retryAfter)
                .containsExactly(429, "3600");
    }

    @Test
    void session_answerOfUnknownShape_isReported() {
        SearchQuery query = givenSearchOfUnknownShape();

        assertThatThrownBy(() -> adapter().session(heard).search(query, Duration.ofDays(1), 0))
                .isExactlyInstanceOf(SourceException.class);

        assertThat(heard.answers()).extracting(SiteAnswer::status).containsExactly(200);
    }

    @Test
    void search_answerOfUnknownShape_throwsSourceException() {
        SearchQuery query = givenSearchOfUnknownShape();

        assertThatThrownBy(() -> adapter().search(query, Duration.ofDays(1), 0))
                .isExactlyInstanceOf(SourceException.class);
    }

    @Test
    void fetchText_blocked_throwsSourceBlocked() {
        String id = givenVacancyBlocked();

        assertThatThrownBy(() -> adapter().fetchText(id)).isInstanceOf(SourceBlockedException.class);
    }
}
