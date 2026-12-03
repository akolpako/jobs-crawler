package io.github.akolpako.jobscrawler.application.vacancy;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.Decision;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.OtherMarkInUse;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.PreparationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.ReasonInUse;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.DuplicateApplicationException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.OtherMark;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyTraces;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * An application recorded for an applied vacancy links to its first source, the employer's own posting when the
 * vacancy was merged, and takes the note and files of its preparation; a posting that hides the employer
 * is recorded under {@value #HIDDEN_EMPLOYER}.
 * A decision that lost to a concurrent write of the vacancy is decided again on the stored vacancy: a transition
 * that no longer applies then fails. A rejection names a reason of the active criteria
 * ({@link io.github.akolpako.jobscrawler.domain.evaluation.Criteria#rejectReasons()}); without criteria only
 * {@value RejectReason#OTHER} is there.
 *
 * <p>The vacancy and its application are two writes. {@code Applied} on a vacancy already {@code applied} changes no
 * vacancy and records the application when it is missing, so a call that failed between the two writes is finished by
 * calling it again; of two calls at once, the unique vacancy of an application lets one record it.
 */
public class DecisionService implements DecideUseCase {

    static final String HIDDEN_EMPLOYER = "Hidden employer";

    /** The rejections that order the reasons: those of the last 30 days. */
    static final Duration RECENT = Duration.ofDays(30);

    private final VacancyRepository vacancies;
    private final ApplicationRepository applications;
    private final CriteriaRepository criteria;
    private final VacancyTraces traces;
    private final PipelineClock clock;

    public DecisionService(
            VacancyRepository vacancies,
            ApplicationRepository applications,
            CriteriaRepository criteria,
            VacancyTraces traces,
            PipelineClock clock) {
        this.vacancies = vacancies;
        this.applications = applications;
        this.criteria = criteria;
        this.traces = traces;
        this.clock = clock;
    }

    @Override
    public List<ReasonInUse> rejectReasons() {
        List<RejectReason> reasons = reasonsOfCriteria();
        Instant since = clock.now().minus(RECENT);
        Map<String, Integer> recent = traces.countRejectionsSince(since);
        Comparator<RejectReason> byUse = Comparator.comparing(reason -> -recent.getOrDefault(reason.key(), 0));
        return Stream.concat(
                        reasons.stream()
                                .filter(reason -> !reason.key().equals(RejectReason.OTHER))
                                .sorted(byUse),
                        Stream.of(RejectReason.other()))
                .map(reason -> new ReasonInUse(reason, recent.getOrDefault(reason.key(), 0)))
                .toList();
    }

    @Override
    public List<OtherMarkInUse> otherMarks() {
        Instant since = clock.now().minus(RECENT);
        Map<String, List<OtherMark>> byText = traces.findOtherMarksSince(since).stream()
                .collect(Collectors.groupingBy(mark -> sameText(mark.text())));
        Comparator<List<OtherMark>> order = Comparator.<List<OtherMark>>comparingInt(List::size)
                .reversed()
                .thenComparing(DecisionService::latest, Comparator.reverseOrder());
        return byText.values().stream()
                .sorted(order)
                .map(same -> {
                    OtherMark last = same.stream()
                            .max(Comparator.comparing(OtherMark::evaluatedAt))
                            .orElseThrow();
                    return new OtherMarkInUse(last.text(), same.size());
                })
                .toList();
    }

    private static String sameText(String text) {
        return text.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static Instant latest(List<OtherMark> marks) {
        return marks.stream()
                .map(OtherMark::evaluatedAt)
                .max(Comparator.naturalOrder())
                .orElse(Instant.MIN);
    }

    @Override
    public Vacancy decide(String vacancyId, Decision decision, Actor by) {
        RejectReason reason = decision instanceof Decision.Reject reject ? requireReason(reject.reason()) : null;
        Vacancy decided = OptimisticRetry.call(() -> {
            Vacancy vacancy = vacancies.findById(vacancyId).orElseThrow(() -> new UnknownVacancyException(vacancyId));
            Instant now = clock.now();
            switch (decision) {
                case Decision.Shortlist shortlist -> vacancy.shortlist(by, now);
                case Decision.Reject reject -> vacancy.reject(Objects.requireNonNull(reason, "reason"), by, now);
                case Decision.Applied applied -> {
                    if (vacancy.status() == VacancyStatus.APPLIED) {
                        return vacancy;
                    }
                    vacancy.markApplied(by, now);
                }
                case Decision.BackToReview back -> vacancy.backToReview(by, now);
                case Decision.ReturnToQueue back -> {
                    if (vacancy.status() != VacancyStatus.FILTERED) {
                        throw new IllegalTransitionException("Vacancy " + vacancyId + " is " + vacancy.status()
                                + ", only a filtered one goes back to the queue");
                    }
                    vacancy.returnToEvaluation(by, now);
                }
            }
            return vacancies.update(vacancy);
        });
        if (decision instanceof Decision.Applied
                && applications.findByVacancyId(vacancyId).isEmpty()) {
            try {
                applications.insert(applicationFor(decided, vacancyId));
            } catch (DuplicateApplicationException e) {
                // Another call recorded it just now.
            }
        }
        return decided;
    }

    @Override
    public Vacancy prepare(String vacancyId, PreparationUpdate update, Actor by) {
        return OptimisticRetry.call(() -> {
            Vacancy vacancy = vacancies.findById(vacancyId).orElseThrow(() -> new UnknownVacancyException(vacancyId));
            Instant now = clock.now();
            if (update.status() == VacancyStatus.PREPARING) {
                vacancy.startPreparation(update.change(), by, now);
            } else {
                vacancy.markPrepared(update.change(), by, now);
            }
            return vacancies.update(vacancy);
        });
    }

    @Override
    public Vacancy watch(String vacancyId, boolean watched) {
        return OptimisticRetry.call(() -> {
            Vacancy vacancy = vacancies.findById(vacancyId).orElseThrow(() -> new UnknownVacancyException(vacancyId));
            if (watched) {
                vacancy.watch();
            } else {
                vacancy.unwatch();
            }
            return vacancies.update(vacancy);
        });
    }

    @Override
    public Vacancy addNote(String vacancyId, String note) {
        return OptimisticRetry.call(() -> {
            Vacancy vacancy = vacancies.findById(vacancyId).orElseThrow(() -> new UnknownVacancyException(vacancyId));
            vacancy.addDecision(note, clock.now());
            return vacancies.update(vacancy);
        });
    }

    private List<RejectReason> reasonsOfCriteria() {
        return criteria.findActive()
                .map(CriteriaVersion::criteria)
                .map(active -> active.rejectReasons())
                .orElse(List.of(RejectReason.other()));
    }

    private RejectReason requireReason(String key) {
        List<RejectReason> reasons = reasonsOfCriteria();
        Map<String, RejectReason> byKey =
                reasons.stream().collect(Collectors.toMap(RejectReason::key, Function.identity()));
        RejectReason reason = byKey.get(key);
        if (reason == null) {
            throw new InvalidValueException("Unknown reject reason '" + key + "', use one of: "
                    + reasons.stream().map(RejectReason::key).collect(Collectors.joining(", ")));
        }
        return reason;
    }

    private Application applicationFor(Vacancy vacancy, String vacancyId) {
        String company = vacancy.company();
        Preparation preparation = vacancy.preparation().orElse(null);
        return new Application(
                null,
                company == null || company.isBlank() ? HIDDEN_EMPLOYER : company,
                vacancy.companyId(),
                vacancy.role(),
                vacancyId,
                vacancy.sources().getFirst().url(),
                clock.today(),
                null,
                null,
                preparation == null ? null : preparation.notePath(),
                preparation == null ? List.of() : preparation.files(),
                List.of(),
                null);
    }
}
