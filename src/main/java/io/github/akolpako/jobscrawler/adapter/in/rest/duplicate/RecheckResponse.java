package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.collect.DuplicateRecheck;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a recheck of the review did, see {@link DuplicateRecheck}.
 *
 * @param checked  the vacancies decided on, the sum of {@code verdicts}
 * @param verdicts every verdict with the number of vacancies that got it, zero included
 */
record RecheckResponse(
        String passId,
        int reviewed,
        int skipped,
        int alone,
        int checked,
        @KeysOf(PairVerdict.class) Map<String, Integer> verdicts,
        List<String> errors) {

    static RecheckResponse from(DuplicateRecheck recheck) {
        Map<String, Integer> verdicts = new LinkedHashMap<>();
        Arrays.stream(PairVerdict.values())
                .forEach(verdict ->
                        verdicts.put(ApiKeys.of(verdict), recheck.verdicts().getOrDefault(verdict, 0)));
        return new RecheckResponse(
                recheck.passId(),
                recheck.reviewed(),
                recheck.skipped(),
                recheck.alone(),
                recheck.checked(),
                verdicts,
                recheck.errors());
    }
}
