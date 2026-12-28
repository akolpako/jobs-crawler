package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.RunMeter;
import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.CostProfile;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The short briefs of the companies of a rating batch, one call with a web search each, saved as the agent saves
 * them. A company needs one when it has no fresh short brief and the rating put one of its vacancies above the red
 * band. The call carries only what is known of the company, and is not made when its estimated price is above what
 * is left of the limit by money. A brief the server does not take goes back to the model to correct, without a search.
 * Without a web search a needed brief is skipped and counted; once the provider gives no answer to one, briefs are off
 * for the rest of the run, which goes on and counts those still needed as skipped.
 */
final class BuiltInBriefs {

    private final RunMeter meter;
    private final BuiltInSteps steps;
    private final @Nullable ModelTarget target;
    private final boolean wanted;
    private boolean off;
    private boolean stopped;
    private boolean outOfMoney;

    /**
     * @param target the model of the briefs; {@code null} when the provider or the model cannot search the web or the
     *     model has no price to keep to the limit by money, so that every needed brief is skipped
     * @param wanted whether the user wants briefs; without, none is written and none counted as skipped
     */
    BuiltInBriefs(RunMeter meter, BuiltInSteps steps, @Nullable ModelTarget target, boolean wanted) {
        this.meter = meter;
        this.steps = steps;
        this.target = target;
        this.wanted = wanted;
    }

    /**
     * Writes the briefs the companies of the batch need after its ratings.
     *
     * @param tried the companies a brief was tried for, which get no second one; those tried here are added
     * @return the batch with the companies as saved, when a brief found a recent red flag a company did not have;
     *     empty otherwise
     */
    Optional<Batch> write(Batch batch, List<RatingSubmission> ratings, Set<String> tried) {
        LocalDate today = steps.stores().calendar().today();
        List<Company> needing = needing(batch, ratings, today).stream()
                .filter(company -> !tried.contains(idOf(company)))
                .toList();
        if (!wanted || needing.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Company> saved = new HashMap<>();
        int skipped = 0;
        for (Company company : needing) {
            if (meter.beforeCall().isPresent()) {
                break;
            }
            if (!affordable()) {
                outOfMoney = true;
                break;
            }
            tried.add(idOf(company));
            Optional<Company> written = brief(company, cityOf(batch, company));
            written.ifPresent(found -> saved.put(idOf(found), found));
            skipped += written.isPresent() || stopped ? 0 : 1;
        }
        int done = saved.size();
        int notDone = skipped;
        meter.change(run -> run.counted(BuiltInCounters.briefs(done, notDone)));
        boolean flagged = needing.stream()
                .filter(company -> !company.hasRecentRedFlag(today))
                .map(company -> saved.get(idOf(company)))
                .filter(Objects::nonNull)
                .anyMatch(company -> company.hasRecentRedFlag(today));
        return flagged ? Optional.of(withCompanies(batch, saved)) : Optional.empty();
    }

    /** Whether a brief was not started because the money left did not pay for its estimate. */
    boolean skippedForMoney() {
        return outOfMoney;
    }

    /** Whether the money left pays for the next brief; one that makes no call costs nothing. */
    private boolean affordable() {
        ModelTarget model = target;
        return model == null || off || meter.affordable(model.ref(), CostProfile::brief, 1) > 0;
    }

    private Optional<Company> brief(Company company, @Nullable String city) {
        ModelTarget model = target;
        if (model == null || off) {
            return Optional.empty();
        }
        List<ModelCorrection> corrections = new ArrayList<>();
        BriefReply reply = ask(model, company, city, corrections);
        BriefReply.Refused searched = reply instanceof BriefReply.Refused first ? first : null;
        while (reply instanceof BriefReply.Refused rejected
                && corrections.size() < BuiltInFilter.CORRECTIONS
                && meter.beforeCall().isEmpty()) {
            corrections.add(new ModelCorrection(rejected.answer(), rejected.problem()));
            reply = ask(model, company, city, corrections);
        }
        return switch (reply) {
            case null -> Optional.empty();
            case BriefReply.Written written -> save(company, written.brief(), searched);
            case BriefReply.Refused rejected -> none(company, rejected.problem());
            case BriefReply.NotWritten notWritten -> none(company, notWritten.problem());
        };
    }

    /** One call; {@code null} when the provider gave no answer. */
    private @Nullable BriefReply ask(
            ModelTarget model, Company company, @Nullable String city, List<ModelCorrection> corrections) {
        try {
            BriefReply reply = steps.model()
                    .brief(new BriefCall(
                            model,
                            steps.guides().part(GuidePart.BRIEF),
                            steps.language(),
                            company.name(),
                            company.aliases(),
                            city,
                            corrections));
            meter.used(model, reply.usage());
            return reply;
        } catch (ProviderException e) {
            switch (e.failure()) {
                case CANCELLED -> stopped = true;
                case TOO_LARGE -> none(company, String.valueOf(e.getMessage()));
                case KEY_REJECTED, BILLING, MODEL_UNAVAILABLE, REJECTED_REQUEST, RATE_LIMITED, UNAVAILABLE ->
                    switchOff(e);
                case WEB_SEARCH_UNAVAILABLE -> {
                    switchOff(e);
                    meter.change(run -> run.blockTask(AiTask.COMPANY_BRIEFS, TaskProblem.WEB_SEARCH_UNAVAILABLE));
                }
            }
            return null;
        }
    }

    /** No further brief of this run is asked for. */
    private void switchOff(ProviderException e) {
        off = true;
        meter.change(run -> run.addError(TaskFailure.off(AiTask.COMPANY_BRIEFS, String.valueOf(e.getMessage()))));
    }

    private Optional<Company> none(Company company, String problem) {
        meter.change(run -> run.addError("No brief of " + company.name() + ": " + problem));
        return Optional.empty();
    }

    /**
     * @param searched the first answer, when what is saved is its correction, which did not search; {@code null}
     *     otherwise
     */
    private Optional<Company> save(Company company, BriefUpdate brief, BriefReply.@Nullable Refused searched) {
        BriefUpdate sourced = searched != null && brief.sources().isEmpty()
                ? brief.withSearch(searched.sources(), searched.searchSuggestions())
                : brief;
        try {
            return Optional.of(steps.companies().saveBrief(idOf(company), sourced));
        } catch (InvalidValueException | UnknownCompanyException e) {
            return none(company, String.valueOf(e.getMessage()));
        }
    }

    /** The companies without a fresh short brief one of whose vacancies the rating put above the red band. */
    private static List<Company> needing(Batch batch, List<RatingSubmission> ratings, LocalDate today) {
        Criteria criteria = batch.criteria().criteria();
        Map<String, RatingVerdict> verdicts = new HashMap<>();
        ratings.stream()
                .filter(rating -> rating.verdict() != null)
                .forEach(rating -> verdicts.put(rating.vacancyId(), Objects.requireNonNull(rating.verdict())));
        return batch.companies().stream()
                .filter(company -> company.id() != null)
                .filter(company -> stale(company.brief().shortBrief(), today))
                .filter(company -> batch.vacancies().stream()
                        .filter(vacancy -> idOf(company).equals(vacancy.companyId()))
                        .map(vacancy -> verdicts.get(StageBatches.idOf(vacancy)))
                        .filter(Objects::nonNull)
                        .anyMatch(verdict ->
                                criteria.score(verdict.plus(), verdict.minus()).band() != Band.RED))
                .toList();
    }

    private static boolean stale(Company.@Nullable Brief brief, LocalDate today) {
        return brief == null || brief.stale(today);
    }

    private static @Nullable String cityOf(Batch batch, Company company) {
        return batch.vacancies().stream()
                .filter(vacancy -> idOf(company).equals(vacancy.companyId()))
                .map(vacancy -> batch.placesOf(vacancy).judgedCity(vacancy.city()))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private static Batch withCompanies(Batch batch, Map<String, Company> saved) {
        return new Batch(
                batch.id(),
                batch.stage(),
                batch.leasedUntil(),
                batch.criteria(),
                batch.vacancies(),
                batch.companies().stream()
                        .map(company -> saved.getOrDefault(idOf(company), company))
                        .toList(),
                batch.places(),
                batch.located());
    }

    private static String idOf(Company company) {
        return Objects.requireNonNull(company.id(), "stored company has no id");
    }
}
