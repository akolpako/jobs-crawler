package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Hands vacancies to the evaluating agent in leased batches and takes its verdicts. The server does not
 * know when an evaluation starts or ends: the journal gets a run per stage that the first batch opens and that ends
 * when the queue is empty and every batch is submitted, or fails when the last lease runs out with vacancies still
 * waiting, or ends when the agent stopped: no lease was live for {@value #LEASE_MINUTES} minutes after the last
 * submission.
 */
public interface EvaluateUseCase {

    /**
     * Leases the next waiting vacancies of the stage for {@value #LEASE_MINUTES} minutes. A rating batch keeps the
     * vacancies of one company together, so it may hold more than {@code size}. A batch holds fewer vacancies when their texts together would
     * be too long for the agent to read in one answer; the first vacancy or company is taken whatever its length.
     *
     * @param size  how many vacancies the agent wants, from 1 to {@value #MAX_BATCH}
     * @param model the model the agent runs on, recorded in the stage's run; {@code null} when it does not say
     * <p>A filter batch also takes up to {@value #SPELLINGS} spellings of places waiting for the agent, the most
     * named first, under the same lease; it is handed out with spellings alone when no vacancy waits.
     *
     * @return empty when nothing waits for the stage
     * @throws CriteriaNotConfiguredException when no criteria are saved
     * @throws InvalidValueException       when {@code size} is out of range or {@code model} is blank or too long
     */
    default Optional<Batch> nextBatch(EvaluationStage stage, int size, @Nullable String model) {
        return nextBatch(stage, size, model, Set.of());
    }

    /**
     * Leases the next waiting vacancies as {@link #nextBatch(EvaluationStage, int, String)} does, passing over the
     * vacancies and the keys of spellings of places in {@code exclude}: the server's own run leaves out those it gave
     * up on.
     */
    default Optional<Batch> nextBatch(EvaluationStage stage, int size, @Nullable String model, Set<String> exclude) {
        return nextBatch(stage, size, model, exclude, null);
    }

    /**
     * Leases the next waiting vacancies as {@link #nextBatch(EvaluationStage, int, String, Set)} does for a run of
     * the built-in evaluation: a record of the stage this batch opens belongs to that run, so the journal tells its
     * steps from the agent's and the run closes the record when it ends. The first company of a rating batch is
     * taken whole even when it is larger than {@code size}, but not when it is larger than what the money left of
     * the run pays for.
     *
     * @param builtIn {@code null} for the agent
     * @return empty when nothing waits for the stage; a batch without vacancies and spellings when the first company
     *     waiting is larger than {@link BuiltInTake#mostByMoney()}
     */
    Optional<Batch> nextBatch(
            EvaluationStage stage,
            int size,
            @Nullable String model,
            Set<String> exclude,
            @Nullable BuiltInTake builtIn);

    /**
     * Puts vacancies of a batch back in the queue without verdicts, so that a batch given up on is not left to run
     * out its lease. A vacancy no longer leased to the batch is left as it is.
     *
     * @param vacancyIds the vacancies to put back; empty for every vacancy of the batch still without a verdict and
     *     every spelling of a place it holds without an answer
     * @return how many went back
     */
    int release(String batchId, List<String> vacancyIds);

    /**
     * Records verdicts of the hard filters for vacancies of a {@link EvaluationStage#FILTER} batch. Every verdict
     * is checked before the first one is stored: an invalid one stores nothing.
     *
     * @throws UnknownBatchException     when the batch is unknown, of the other stage or its lease ran out
     * @throws CriteriaChangedException  when the criteria changed since the batch was taken
     * @throws InvalidValueException  when a vacancy is not in the batch, already has a verdict or appears twice,
     *                                   or a verdict names a hard filter or flag the criteria do not have
     */
    default Submitted submitFilter(String batchId, List<FilterSubmission> verdicts) {
        return submitFilter(batchId, verdicts, List.of());
    }

    /**
     * Records the answers on spellings of the batch, then the verdicts as {@link #submitFilter(String, List)} does, so
     * a reject by a city weighs the places the call gives. An answer on a spelling not held by the batch, or with a wrong path, is dropped with the reason in
     * {@link Submitted#places()}; the verdicts stand. A call may carry answers alone. When no vacancy of the batch
     * waits for a verdict after the call, the spellings it still holds and the call did not answer are freed at once
     * and named in
     * {@link Submitted#unanswered()}.
     *
     * @throws UnknownBatchException when the call carries answers alone and the batch holds neither vacancies nor
     *                               spellings
     * @throws InvalidValueException when the call carries neither verdicts nor answers
     * @throws VerdictsRefusedException instead of the exceptions of {@link #submitFilter(String, List)}, when the call
     *                               of the agent carried answers on places: they stay as they were taken
     */
    default Submitted submitFilter(String batchId, List<FilterSubmission> verdicts, List<SpellingAnswer> places) {
        return submitFilter(batchId, verdicts, places, Actor.AGENT);
    }

    /**
     * Records verdicts and answers as {@link #submitFilter(String, List, List)} does.
     *
     * @param by {@link Actor#AGENT}, or {@link Actor#BUILT_IN} for a run of the built-in evaluation
     */
    default Submitted submitFilter(
            String batchId, List<FilterSubmission> verdicts, List<SpellingAnswer> places, Actor by) {
        return submitFilter(batchId, verdicts, places, Set.of(), by);
    }

    /**
     * Records verdicts and answers of the agent as {@link #submitFilter(String, List, List)} does.
     *
     * @param refusedPlaces keys of spellings the agent answered in a form refused before the call; the batch keeps
     *                      holding them as it keeps a spelling whose answer this call refuses
     */
    default Submitted submitFilter(
            String batchId, List<FilterSubmission> verdicts, List<SpellingAnswer> places, Set<String> refusedPlaces) {
        return submitFilter(batchId, verdicts, places, refusedPlaces, Actor.AGENT);
    }

    /**
     * Records verdicts and answers as {@link #submitFilter(String, List, List, Set)} does.
     *
     * @param by {@link Actor#AGENT}, or {@link Actor#BUILT_IN} for a run of the built-in evaluation
     */
    Submitted submitFilter(
            String batchId,
            List<FilterSubmission> verdicts,
            List<SpellingAnswer> places,
            Set<String> refusedPlaces,
            Actor by);

    /**
     * Writes the text of a refused submission into the errors of the stage's record, opening one when none runs, so
     * that a refusal the agent met stays visible after the agent answered.
     *
     * @param refusal the refusal in English, as the agent was told it
     */
    void recordRefusal(EvaluationStage stage, String refusal);

    /**
     * Records ratings for vacancies of a {@link EvaluationStage#RATING} batch, as {@link #submitFilter} does. A
     * submission may instead reject the vacancy on a hard filter the rating found failing: it is filtered out with
     * the rating as the deciding step.
     *
     * @throws InvalidValueException as in {@link #submitFilter}, or when a rating names a plus or minus the
     *                                  criteria do not have, or a rejection's quote is not in the vacancy
     */
    default Submitted submitRating(String batchId, List<RatingSubmission> ratings) {
        return submitRating(batchId, ratings, Actor.AGENT);
    }

    /**
     * Records ratings as {@link #submitRating(String, List)} does.
     *
     * @param by {@link Actor#AGENT}, or {@link Actor#BUILT_IN} for a run of the built-in evaluation
     */
    Submitted submitRating(String batchId, List<RatingSubmission> ratings, Actor by);

    /**
     * What the agent does at each stage now, filter first. Closes the stage records that are over on the way, as
     * every call of this use case does: when nothing waits, when the last lease ran out, or when no lease was live
     * for {@value #LEASE_MINUTES} minutes since the last submission. It changes no vacancy: those to filter
     * again go back only when a batch is taken. Without criteria nothing can be leased:
     * every stage reads as idle.
     */
    List<EvaluationActivity> activity();

    /** How long a batch is leased. */
    int LEASE_MINUTES = 30;

    /** The most spellings of places in one filter batch. */
    int SPELLINGS = 10;

    /** The largest batch an agent can ask for. */
    int MAX_BATCH = 50;
}
