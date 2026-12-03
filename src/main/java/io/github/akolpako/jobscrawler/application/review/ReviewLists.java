package io.github.akolpako.jobscrawler.application.review;

import io.github.akolpako.jobscrawler.application.port.in.review.Review;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.DuplicatePair;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.Duplicates;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewFlag;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewList;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewRow;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Breakdown;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The lists of the review: the {@code new} vacancies by the band of their score, those on the watch list instead of
 * their bands, the possible duplicates
 * and the vacancies rejected in the last 30 days. Numbers and keys of a rating are explained by the criteria version
 * it was made with, which may be older than the active one.
 */
public final class ReviewLists {

    static final String WATCH_NAME = "Watch list";
    static final String WATCH_RULE = "Companies and vacancies on hold: rated as any other, no letter yet";
    static final String DUPLICATES_NAME = "Possible duplicates";
    static final String DUPLICATES_RULE = "Alike, but not sure enough to merge";

    static final String REJECTED_NAME = "Rejected";
    static final String REJECTED_RULE =
            "Turned down in the last 30 days, newest first. Back to Review returns one to " + "its band";

    /** How long a rejected vacancy stays in the review to be taken back. */
    private static final Duration REJECTED_FOR = Duration.ofDays(30);

    /** A doubtful pair shows while its later vacancy still waits for the agent or the user. */
    /** Best first within a band: the higher score, then the freshest posting, then the latest stored. */
    private static final Comparator<ReviewRow> ROW_ORDER = Comparator.comparing(
                    ReviewLists::scoreOf, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(row -> row.vacancy().postedAt(), Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(row -> row.vacancy().discoveredAt(), Comparator.reverseOrder());

    private final VacancyRepository vacancies;
    private final CompanyRepository companies;
    private final CriteriaRepository criteria;
    private final SettingsRepository settings;
    private final PipelineClock clock;

    public ReviewLists(
            VacancyRepository vacancies,
            CompanyRepository companies,
            CriteriaRepository criteria,
            SettingsRepository settings,
            PipelineClock clock) {
        this.vacancies = vacancies;
        this.companies = companies;
        this.criteria = criteria;
        this.settings = settings;
        this.clock = clock;
    }

    /** The doubtful pairs whose later vacancy is still open, latest first; a pair whose original is gone drops out. */
    Duplicates duplicates() {
        double threshold = settings.find().map(Settings::dedupThreshold).orElse(Settings.DEFAULT_DEDUP_THRESHOLD);
        List<DuplicatePair> pairs = vacancies.findDuplicates(DuplicateLink.Kind.DOUBTFUL).stream()
                .filter(vacancy -> Objects.requireNonNull(vacancy.duplicateOf(), "a duplicate has a link")
                        .waitsForUser(vacancy.status()))
                .sorted(Comparator.comparing(Vacancy::discoveredAt, Comparator.reverseOrder()))
                .flatMap(vacancy -> pair(vacancy).stream())
                .toList();
        return new Duplicates(DUPLICATES_NAME, DUPLICATES_RULE, threshold, pairs);
    }

    private Optional<DuplicatePair> pair(Vacancy vacancy) {
        DuplicateLink link = Objects.requireNonNull(vacancy.duplicateOf(), "a duplicate has a link");
        return vacancies.findById(link.vacancyId()).map(original -> new DuplicatePair(vacancy, original, link));
    }

    /** The vacancies rejected in the last 30 days, the latest rejection first; one without a rating is left out. */
    ReviewList rejected() {
        LocalDate today = clock.today();
        List<Vacancy> rejected = vacancies.findRejectedSince(clock.now().minus(REJECTED_FOR)).stream()
                .sorted(Comparator.comparing(ReviewLists::rejectedAt, Comparator.reverseOrder()))
                .toList();
        Lookup lookup = new Lookup(rejected);
        List<ReviewRow> rows = new ArrayList<>();
        for (Vacancy vacancy : rejected) {
            vacancy.evaluation()
                    .findRating()
                    .ifPresent(rating -> rows.add(row(
                            vacancy,
                            rating,
                            lookup.criteria(
                                    vacancy.evaluation().findCriteriaVersion().orElse(null)),
                            lookup.company(vacancy.companyId()),
                            today)));
        }
        return new ReviewList(Review.REJECTED_LIST, REJECTED_NAME, REJECTED_RULE, rows);
    }

    private static Instant rejectedAt(Vacancy vacancy) {
        return StatusChange.lastMoveTo(vacancy.history(), VacancyStatus.REJECTED)
                .orElseThrow();
    }

    List<ReviewList> build() {
        LocalDate today = clock.today();
        List<Vacancy> fresh = vacancies.findByStatus(VacancyStatus.NEW);
        Lookup lookup = new Lookup(fresh);
        Map<String, List<ReviewRow>> groups = new LinkedHashMap<>();
        for (Band band : Band.values()) {
            groups.put(band.key(), new ArrayList<>());
        }
        List<ReviewRow> watched = new ArrayList<>();
        for (Vacancy vacancy : fresh) {
            Rating rating = vacancy.evaluation().findRating().orElse(null);
            if (rating == null) {
                continue;
            }
            Criteria ratedBy =
                    lookup.criteria(vacancy.evaluation().findCriteriaVersion().orElse(null));
            Company company = lookup.company(vacancy.companyId());
            ReviewRow row = row(vacancy, rating, ratedBy, company, today);
            if (vacancy.watched()) {
                watched.add(row);
                continue;
            }
            groups.computeIfAbsent(rating.group(), key -> new ArrayList<>()).add(row);
        }
        List<ReviewList> lists = new ArrayList<>();
        groups.forEach((key, rows) -> {
            Optional<Band> band = Band.byKey(key);
            lists.add(new ReviewList(
                    key,
                    band.map(Band::label).orElse("Group " + key),
                    band.map(Band::describe).orElse(""),
                    rows.stream().sorted(ROW_ORDER).toList()));
        });
        lists.add(new ReviewList(
                Review.WATCH_LIST,
                WATCH_NAME,
                WATCH_RULE,
                watched.stream().sorted(ROW_ORDER).toList()));
        return lists;
    }

    private static ReviewRow row(
            Vacancy vacancy, Rating rating, @Nullable Criteria ratedBy, @Nullable Company company, LocalDate today) {
        List<ReviewFlag> flags = new ArrayList<>(ReviewFlag.of(vacancy.evaluation(), ratedBy));
        List<Company.RedFlag> redFlags = company == null ? List.of() : company.recentRedFlags(today);
        List<Rule> minus = Breakdown.rules(rating.minus(), ratedBy == null ? List.of() : ratedBy.minus(), "Minus ");
        return new ReviewRow(
                vacancy,
                company,
                Breakdown.rules(rating.plus(), ratedBy == null ? List.of() : ratedBy.plus(), "Plus "),
                minus,
                flags,
                redFlags);
    }

    private static @Nullable Integer scoreOf(ReviewRow row) {
        Rating rating = row.vacancy().evaluation().findRating().orElse(null);
        Score score = rating == null ? null : rating.score();
        return score == null ? null : score.value();
    }

    /** Criteria versions read once per review, and the companies of its vacancies in one read. */
    private final class Lookup {

        private final Map<Integer, Optional<Criteria>> versions = new HashMap<>();
        private final Map<String, Company> companiesById = new HashMap<>();

        Lookup(List<Vacancy> shown) {
            List<String> ids = shown.stream()
                    .map(Vacancy::companyId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            companies
                    .findByIds(ids)
                    .forEach(company -> companiesById.put(Objects.requireNonNull(company.id()), company));
        }

        @Nullable
        Criteria criteria(@Nullable Integer version) {
            if (version == null) {
                return null;
            }
            return versions.computeIfAbsent(
                            version, v -> criteria.findByVersion(v).map(CriteriaVersion::criteria))
                    .orElse(null);
        }

        @Nullable
        Company company(@Nullable String id) {
            if (id == null) {
                return null;
            }
            return companiesById.get(id);
        }
    }
}
