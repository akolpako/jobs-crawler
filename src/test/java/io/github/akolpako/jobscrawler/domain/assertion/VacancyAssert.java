package io.github.akolpako.jobscrawler.domain.assertion;

import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.CardMark;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.List;
import org.assertj.core.api.AbstractObjectAssert;
import org.assertj.core.api.Assertions;
import org.assertj.core.api.InstanceOfAssertFactory;
import org.jspecify.annotations.Nullable;

public final class VacancyAssert extends AbstractObjectAssert<VacancyAssert, Vacancy> {

    /** For {@code get(VacancyAssert.VACANCY)} on an Optional and {@code singleElement(VacancyAssert.VACANCY)}. */
    public static final InstanceOfAssertFactory<Vacancy, VacancyAssert> VACANCY =
            new InstanceOfAssertFactory<>(Vacancy.class, VacancyAssert::assertThat);

    private VacancyAssert(Vacancy actual) {
        super(actual, VacancyAssert.class);
    }

    public static VacancyAssert assertThat(Vacancy actual) {
        return new VacancyAssert(actual);
    }

    public VacancyAssert hasStatus(VacancyStatus expected) {
        isNotNull();
        Assertions.assertThat(actual.status()).as("status of %s", subject()).isEqualTo(expected);
        return this;
    }

    /**
     * Rejected by its title.
     *
     * @param word the rule word that matched; {@code null} for a vacancy stored before the word was kept
     */
    public VacancyAssert isTitleRejectedFor(@Nullable String word) {
        hasStatus(VacancyStatus.TITLE_REJECTED);
        Assertions.assertThat(actual.titleMatch().orElse(null))
                .as("titleMatch of %s", subject())
                .isEqualTo(word);
        return this;
    }

    public VacancyAssert isRejectedFor(String reason, String label) {
        hasStatus(VacancyStatus.REJECTED);
        Assertions.assertThat(actual.rejection())
                .as("rejection of %s", subject())
                .get()
                .extracting(VacancyState.Rejected::reason, VacancyState.Rejected::label)
                .containsExactly(reason, label);
        return this;
    }

    public VacancyAssert isClosedFor(ClosedReason reason) {
        hasStatus(VacancyStatus.CLOSED);
        Assertions.assertThat(actual.closedReason())
                .as("closedReason of %s", subject())
                .contains(reason);
        return this;
    }

    public VacancyAssert isMergedInto(String primaryId) {
        hasStatus(VacancyStatus.MERGED);
        Assertions.assertThat(actual.mergedInto())
                .as("mergedInto of %s", subject())
                .contains(primaryId);
        return this;
    }

    public VacancyAssert isCompanyBlocked() {
        isNotNull();
        Assertions.assertThat(actual.companyBlocked())
                .as("companyBlocked of %s", subject())
                .isTrue();
        return this;
    }

    public VacancyAssert isWatched() {
        isNotNull();
        Assertions.assertThat(actual.watched()).as("watched of %s", subject()).isTrue();
        return this;
    }

    public VacancyAssert isNotWatched() {
        isNotNull();
        Assertions.assertThat(actual.watched()).as("watched of %s", subject()).isFalse();
        return this;
    }

    public VacancyAssert hasText(@Nullable String expected) {
        isNotNull();
        Assertions.assertThat(actual.text()).as("text of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** What the check of the card left; {@code null} while its card is not judged. */
    public VacancyAssert hasCardMark(@Nullable CardMark expected) {
        isNotNull();
        Assertions.assertThat(actual.cardMark().orElse(null))
                .as("card mark of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** Filtered out by the check of its card for exactly these rules, in this order, with no text. */
    public VacancyAssert isFilteredByCard(RuleBreach... rules) {
        hasStatus(VacancyStatus.FILTERED);
        hasText(null);
        Assertions.assertThat(actual.evaluation().findFilter())
                .as("filter of %s", subject())
                .get()
                .extracting(FilterResult::step, FilterResult::rules)
                .containsExactly(FilterResult.Step.CARD, List.of(rules));
        return this;
    }

    /** Stands in exactly these places, in this order; in none when called without arguments. */
    public VacancyAssert hasPlaces(String... expected) {
        isNotNull();
        Assertions.assertThat(actual.placeIds()).as("places of %s", subject()).containsExactly(expected);
        return this;
    }

    public VacancyAssert hasPreparation(Preparation expected) {
        isNotNull();
        Assertions.assertThat(actual.preparation())
                .as("preparation of %s", subject())
                .contains(expected);
        return this;
    }

    /** The check of the CV file of its preparation; {@code null} for none, a vacancy without a preparation too. */
    public VacancyAssert hasCvCheck(@Nullable CvCheck expected) {
        isNotNull();
        Assertions.assertThat(actual.preparation().map(Preparation::cvCheck).orElse(null))
                .as("CV check of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    public VacancyAssert hasTranslation(@Nullable Translation expected) {
        isNotNull();
        Assertions.assertThat(actual.translation())
                .as("translation of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    public VacancyAssert hasVersion(@Nullable Long expected) {
        isNotNull();
        Assertions.assertThat(actual.version()).as("version of %s", subject()).isEqualTo(expected);
        return this;
    }

    /**
     * The last entry of its history, with no rules.
     *
     * @param from {@code null} for the first entry, when the vacancy was discovered
     */
    public VacancyAssert hasLastChange(Instant at, @Nullable VacancyStatus from, VacancyStatus to, Actor by) {
        return hasLastChange(at, from, to, by, List.of());
    }

    /** The last entry of its history, a move to {@code filtered} naming the keys of {@code rules}. */
    public VacancyAssert hasLastChange(
            Instant at, @Nullable VacancyStatus from, VacancyStatus to, Actor by, List<String> rules) {
        isNotNull();
        Assertions.assertThat(actual.history())
                .as("history of %s", subject())
                .last()
                .isEqualTo(new StatusChange(at, from, to, by, rules, null));
        return this;
    }

    /** The last entry of its history, a move to {@code closed} for {@code reason}. */
    public VacancyAssert hasLastChangeClosing(Instant at, VacancyStatus from, ClosedReason reason, Actor by) {
        isNotNull();
        Assertions.assertThat(actual.history())
                .as("history of %s", subject())
                .last()
                .isEqualTo(new StatusChange(at, from, VacancyStatus.CLOSED, by, List.of(), reason));
        return this;
    }

    /** Its postings in order, each as {@code source:externalId}. */
    public VacancyAssert hasPostings(String... expected) {
        isNotNull();
        Assertions.assertThat(actual.sources())
                .as("postings of %s", subject())
                .extracting(ref -> ref.source() + ":" + ref.externalId())
                .containsExactly(expected);
        return this;
    }

    /** Its postings the sites took down, each as {@code source:externalId}, in order. */
    public VacancyAssert hasTakenDownPostings(String... expected) {
        isNotNull();
        Assertions.assertThat(actual.sources())
                .as("postings taken down of %s", subject())
                .filteredOn(SourceRef::gone)
                .extracting(ref -> ref.source() + ":" + ref.externalId())
                .containsExactly(expected);
        return this;
    }

    /** Linked to vacancy {@code vacancyId} as a duplicate of {@code kind}, whatever the similarity. */
    public VacancyAssert isDuplicateOf(String vacancyId, DuplicateLink.Kind kind) {
        isNotNull();
        Assertions.assertThat(actual.duplicateOf())
                .as("duplicateOf of %s", subject())
                .isNotNull()
                .extracting(DuplicateLink::vacancyId, DuplicateLink::kind)
                .containsExactly(vacancyId, kind);
        return this;
    }

    public VacancyAssert hasNoDuplicate() {
        isNotNull();
        Assertions.assertThat(actual.duplicateOf())
                .as("duplicateOf of %s", subject())
                .isNull();
        return this;
    }

    public SourceRefAssert firstSource() {
        isNotNull();
        Assertions.assertThat(actual.sources()).as("sources of %s", subject()).isNotEmpty();
        return SourceRefAssert.assertThat(actual.sources().getFirst()).as("first source of %s", subject());
    }

    public EvaluationAssert evaluation() {
        isNotNull();
        return EvaluationAssert.assertThat(actual.evaluation()).as("evaluation of %s", subject());
    }

    /** Every field equal, the id and the version included; a state or an evaluation of another type differs. */
    public VacancyAssert hasSameStateAs(Vacancy expected) {
        isNotNull();
        Assertions.assertThat(actual)
                .as(subject())
                .usingRecursiveComparison()
                .withStrictTypeChecking()
                .isEqualTo(expected);
        return this;
    }

    private String subject() {
        String self = "vacancy " + (actual.id() != null ? actual.id() : "'" + actual.role() + "'");
        return descriptionText().isEmpty() ? self : self + " (" + descriptionText() + ")";
    }
}
