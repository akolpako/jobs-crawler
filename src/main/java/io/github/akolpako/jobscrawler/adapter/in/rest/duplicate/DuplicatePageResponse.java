package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.DuplicatePair;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * A page of the pairs: the fields of a page and the numbers of all pairs.
 *
 * @param total  pairs of the verdicts asked, on all pages
 * @param counts all pairs by the verdict of their latest decision, every verdict present, regardless of the ones
 *               asked
 */
record DuplicatePageResponse(
        List<DuplicatePairBody> items,
        int page,
        int size,
        long total,
        @KeysOf(JournalVerdict.class) Map<String, Long> counts) {

    static DuplicatePageResponse of(
            ResultPage<DuplicatePair> found,
            Function<DuplicatePair, DuplicatePairBody> mapper,
            Map<JournalVerdict, Long> pairCounts) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (JournalVerdict verdict : JournalVerdict.values()) {
            counts.put(ApiKeys.of(verdict), pairCounts.getOrDefault(verdict, 0L));
        }
        return new DuplicatePageResponse(
                found.items().stream().map(mapper).toList(),
                found.paging().page(),
                found.paging().size(),
                found.total(),
                counts);
    }
}
