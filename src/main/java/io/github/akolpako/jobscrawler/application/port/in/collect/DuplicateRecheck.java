package io.github.akolpako.jobscrawler.application.port.in.collect;

import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What one pass of {@link RecheckDuplicatesUseCase} did.
 *
 * @param passId   the id its entries carry in the journal of duplicates as their run
 * @param reviewed the vacancies in the review when the pass started
 * @param skipped  those left as they were: linked to a possible duplicate already, or out of the review by
 *                 their turn
 * @param alone    those with no other vacancy of their company to compare with
 * @param verdicts the decisions taken on the others, by verdict; a verdict nobody got is missing
 * @param errors   one line per vacancy the pass could not decide on; it stays as it was
 */
public record DuplicateRecheck(
        String passId, int reviewed, int skipped, int alone, Map<PairVerdict, Integer> verdicts, List<String> errors) {

    public DuplicateRecheck {
        Objects.requireNonNull(passId, "passId");
        verdicts = Collections.unmodifiableMap(
                verdicts.isEmpty() ? new EnumMap<>(PairVerdict.class) : new EnumMap<>(verdicts));
        errors = List.copyOf(errors);
    }

    /** The vacancies the pass decided on. */
    public int checked() {
        return verdicts.values().stream().mapToInt(Integer::intValue).sum();
    }
}
