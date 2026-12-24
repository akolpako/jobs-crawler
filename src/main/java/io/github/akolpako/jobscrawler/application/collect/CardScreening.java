package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.evaluation.CardVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelChooser;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.run.CardCheckCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.CardAdvice;
import io.github.akolpako.jobscrawler.domain.vacancy.CardCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.CardMark;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Asks the small model which of the source's cards waiting for their text the active hard rules reject, before any
 * text is downloaded. A card is judged once per filter of the criteria: a mark under a version that filters like the
 * active one stands, and a card the user returned is never sent. The step runs only when the source has it switched
 * on and a key is stored, within the limits of {@link CardBudget}. Whatever goes wrong with the model, the step ends
 * with its outcome and a line in the run's errors, and the texts are downloaded as without it.
 */
final class CardScreening {

    private static final CardCheckCounters UNANSWERED = new CardCheckCounters(0, 0, 0, 1);
    private static final CardCheckCounters JUDGED = new CardCheckCounters(1, 0, 0, 0);
    private static final CardCheckCounters REJECTED = new CardCheckCounters(1, 1, 0, 0);
    private static final CardCheckCounters DEFERRED = new CardCheckCounters(1, 0, 1, 0);

    private final SourceRun run;
    private final VacancyPages pages;
    private final CollectStores stores;
    private final CardScreeningParts parts;
    private final MainLanguage language;

    CardScreening(
            SourceRun run, VacancyPages pages, CollectStores stores, CardScreeningParts parts, MainLanguage language) {
        this.run = run;
        this.pages = pages;
        this.stores = stores;
        this.parts = parts;
        this.language = language;
    }

    void run() {
        if (!run.config().cardCheck()) {
            return;
        }
        CollectProgress progress = run.progress();
        progress.startCardCheck();
        progress.cardEnded(screen());
        progress.progress();
    }

    private CardCheckOutcome screen() {
        Instant start = now();
        ModelSettings settings = parts.models().settings().find().orElse(ModelSettings.DEFAULT);
        ProviderKind provider = settings.provider();
        ApiKey key = parts.models().keys().find(provider).map(ModelKey::key).orElse(null);
        if (key == null) {
            return CardCheckOutcome.NO_KEY;
        }
        ActiveFilter filter = ActiveFilter.read(stores.criteria()).orElse(null);
        if (filter == null) {
            return CardCheckOutcome.DONE;
        }
        List<Vacancy> cards = toJudge(filter);
        if (cards.isEmpty()) {
            return CardCheckOutcome.DONE;
        }
        run.progress().requireNotStopped();
        Set<String> offered;
        try {
            offered = parts.models().keyModels().refreshModels(provider, key).stream()
                    .map(OfferedModel::id)
                    .collect(Collectors.toUnmodifiableSet());
        } catch (ProviderException e) {
            return failed(CardCheckOutcome.PROVIDER_ERROR, e.getMessage());
        }
        ModelTable table = parts.models().tables().table(provider).orElse(null);
        String model = smallModel(settings.choice(), table, offered);
        if (model == null) {
            return failed(CardCheckOutcome.MODEL_UNAVAILABLE, unavailable(settings.choice(), provider));
        }
        KnownModel known = table == null ? null : table.find(model).orElse(null);
        if (table == null || known == null) {
            return failed(
                    CardCheckOutcome.PRICE_UNKNOWN,
                    "no price of the model " + model + " is known, so no card was sent");
        }
        run.progress().cardModel(model);
        ModelTarget target = new ModelTarget(provider, key, model, known.forcedToolChoice());
        Batches batches =
                new Batches(target, table, filter, parts.guides().part(GuidePart.CARD_CHECK), new CardBudget(start));
        return judge(cards, batches);
    }

    /** The cards of the source with no mark that still holds, freshest first. */
    private List<Vacancy> toJudge(ActiveFilter filter) {
        return pages.waiting(List.of(VacancyStatus.DISCOVERED)).stream()
                .filter(pending -> pending.vacancy()
                        .cardMark()
                        .map(mark -> stale(mark, filter))
                        .orElse(true))
                .sorted(TextOrder.FRESHEST_FIRST)
                .map(SourceVacancy::vacancy)
                .toList();
    }

    private static boolean stale(CardMark mark, ActiveFilter filter) {
        return switch (mark) {
            case CardMark.UserReturned _ -> false;
            case CardMark.Judged judged -> !filter.filtersAs(judged.criteriaVersion());
        };
    }

    private @Nullable String smallModel(ModelChoice choice, @Nullable ModelTable table, Set<String> offered) {
        return switch (choice) {
            case ModelChoice.Auto auto ->
                Optional.ofNullable(table)
                        .map(found ->
                                ModelChooser.choose(auto.tier(), found, offered).small())
                        .map(RoleChoice::model)
                        .orElse(null);
            case ModelChoice.Manual manual -> offered.contains(manual.smallModel()) ? manual.smallModel() : null;
        };
    }

    private static String unavailable(ModelChoice choice, ProviderKind provider) {
        return switch (choice) {
            case ModelChoice.Auto auto ->
                "no model of the tier " + auto.tier().name().toLowerCase(Locale.ROOT) + " is available to the key of "
                        + provider.display();
            case ModelChoice.Manual manual ->
                "model " + manual.smallModel() + " is not available to the key of " + provider.display();
        };
    }

    private CardCheckOutcome judge(List<Vacancy> cards, Batches batches) {
        CardBudget budget = batches.budget();
        int next = 0;
        while (next < cards.size()) {
            run.progress().requireNotStopped();
            Optional<CardCheckOutcome> limit = budget.reached(now());
            if (limit.isPresent()) {
                return limit.get();
            }
            List<Vacancy> batch = cards.subList(next, next + budget.nextBatch(cards.size() - next));
            next += batch.size();
            budget.sent(batch.size());
            CardCheckOutcome stopped = batch(batch, batches);
            run.progress().progress();
            if (stopped != null) {
                return stopped;
            }
        }
        return CardCheckOutcome.DONE;
    }

    /** Sends one batch and stores its verdicts; the outcome that ends the step, or {@code null} to go on. */
    private @Nullable CardCheckOutcome batch(List<Vacancy> batch, Batches batches) {
        Map<String, CityPlaces> places = placesOf(batch);
        CardReply reply;
        try {
            reply = ask(batch, batches, places, List.of());
            if (reply instanceof CardReply.Malformed malformed) {
                reply = ask(
                        batch, batches, places, List.of(new ModelCorrection(malformed.answer(), malformed.problem())));
            }
        } catch (ProviderException e) {
            run.progress().cardCounts(unanswered(batch));
            return failed(CardCheckOutcome.PROVIDER_ERROR, e.getMessage());
        }
        return switch (reply) {
            case CardReply.Malformed malformed -> {
                run.progress().cardCounts(unanswered(batch));
                yield failed(
                        CardCheckOutcome.MALFORMED_REPLY,
                        "the answer of the model was not in the shape asked for: " + malformed.problem());
            }
            case CardReply.Answered answered -> {
                run.progress()
                        .cardCounts(store(batch, answered, batches.filter().active()));
                yield null;
            }
        };
    }

    /** Of the cards as stored now: the user may have changed what a spelling means since the step read them. */
    private Map<String, CityPlaces> placesOf(List<Vacancy> batch) {
        List<String> ids = batch.stream().map(Vacancy::id).toList();
        return parts.places()
                .placesOf(stores.vacancies().findByIds(ids).stream()
                        .map(VacancyCity::of)
                        .toList());
    }

    private CardReply ask(
            List<Vacancy> batch, Batches batches, Map<String, CityPlaces> places, List<ModelCorrection> corrections) {
        CardReply reply = parts.model()
                .screenCards(new CardCall(
                        batches.target(),
                        batches.guide(),
                        language,
                        batches.filter().active(),
                        batch,
                        places,
                        corrections));
        String model = batches.target().model();
        BigDecimal cost = batches.table().costOfCall(model, reply.usage()).orElse(BigDecimal.ZERO);
        run.progress().cardUsed(model, reply.usage(), cost);
        batches.budget().spent(cost);
        return reply;
    }

    private static CardCheckCounters unanswered(List<Vacancy> batch) {
        return new CardCheckCounters(0, 0, 0, batch.size());
    }

    /** The places are looked up again: the user may have decided on a spelling while the model answered. */
    private CardCheckCounters store(List<Vacancy> batch, CardReply.Answered answered, CriteriaVersion active) {
        Map<String, CityPlaces> places = placesOf(batch);
        Map<String, CardSubmission> byCard = answered.verdicts().stream()
                .collect(Collectors.toMap(CardSubmission::vacancyId, Function.identity(), (first, more) -> first));
        Instant now = now();
        return batch.stream()
                .map(card -> store(
                        card,
                        byCard.get(card.id()),
                        active,
                        places.getOrDefault(card.id(), CityPlaces.UNRECOGNISED),
                        now))
                .reduce(CardCheckCounters.ZERO, CardCheckCounters::plus);
    }

    private CardCheckCounters store(
            Vacancy card, @Nullable CardSubmission submission, CriteriaVersion active, CityPlaces city, Instant now) {
        if (submission == null) {
            return UNANSWERED;
        }
        CardVerdict verdict;
        try {
            verdict = CardCheck.checked(card, submission.role(), submission.verdict(), active.criteria(), city);
        } catch (InvalidValueException e) {
            return UNANSWERED;
        }
        return save(card, verdict, active, city, now);
    }

    /** Stores the verdict unless the vacancy left the queue meanwhile; such a card is not counted. */
    private CardCheckCounters save(
            Vacancy card, CardVerdict verdict, CriteriaVersion active, CityPlaces city, Instant now) {
        String id = Objects.requireNonNull(card.id(), "stored vacancy has no id");
        VacancyRepository vacancies = stores.vacancies();
        try {
            return OptimisticRetry.call(() -> {
                Vacancy current = vacancies.findById(id).orElse(null);
                if (current == null
                        || current.status() != VacancyStatus.DISCOVERED
                        || current.cardMark()
                                .filter(CardMark.UserReturned.class::isInstance)
                                .isPresent()) {
                    return CardCheckCounters.ZERO;
                }
                CardCheckCounters counted = apply(current, verdict, active, city, now);
                vacancies.update(current);
                return counted;
            });
        } catch (ConcurrentUpdateException | UnknownVacancyException e) {
            run.progress().addError(run.sourceId() + " card check " + id + ": " + e.getMessage());
            return CardCheckCounters.ZERO;
        }
    }

    private static CardCheckCounters apply(
            Vacancy vacancy, CardVerdict verdict, CriteriaVersion active, CityPlaces city, Instant now) {
        return switch (verdict.answer()) {
            case REJECT -> vacancy.rejectByCard(verdict.rules(), active, city, now) ? REJECTED : DEFERRED;
            case LATER -> {
                vacancy.judgeCard(CardAdvice.LATER, active.version(), now);
                yield DEFERRED;
            }
            case DOWNLOAD -> {
                vacancy.judgeCard(CardAdvice.DOWNLOAD, active.version(), now);
                yield JUDGED;
            }
        };
    }

    private CardCheckOutcome failed(CardCheckOutcome outcome, @Nullable String reason) {
        run.progress().addError(run.sourceId() + " card check: " + reason);
        return outcome;
    }

    private Instant now() {
        return run.clock().instant();
    }

    /** What every call of one step shares. */
    private record Batches(
            ModelTarget target, ModelTable table, ActiveFilter filter, String guide, CardBudget budget) {}
}
