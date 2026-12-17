package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param verdict     {@code pass} or {@code reject}
 * @param rules       the hard rules of a rejection, each with the phrase it rests on; empty for a pass
 * @param unconfirmed the rules the agent named whose quote is not in the vacancy, so they did not count
 * @param step        the evaluation step that judged the hard filters: {@code card}, {@code filter} or {@code rating}
 */
record FilterBody(
        @KeysOf(FilterResult.Verdict.class) String verdict,
        List<RuleBody> rules,
        List<RuleBody> unconfirmed,
        @KeysOf(FilterResult.Step.class) String step) {

    static @Nullable FilterBody from(@Nullable FilterResult filter) {
        return filter == null
                ? null
                : new FilterBody(
                        ApiKeys.of(filter.verdict()),
                        RuleBody.listOf(filter.rules()),
                        RuleBody.listOf(filter.unconfirmed()),
                        ApiKeys.of(filter.step()));
    }
}
