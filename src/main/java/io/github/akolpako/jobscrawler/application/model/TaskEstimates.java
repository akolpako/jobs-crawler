package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.CostUnit;
import io.github.akolpako.jobscrawler.application.port.in.model.TaskOption;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.StepCosts;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;

/** What the AI tasks are estimated to cost. The tokens counted on take in thinking and are the same at every effort. */
public final class TaskEstimates {

    /**
     * About what one call for CV recommendations uses: in, the guide, a CV of two pages and the findings; out, the
     * model's thinking and the recommendations after it, paid as output.
     */
    public static final TokenUsage CV_CALL = new TokenUsage(10_000, 7_000, 0, 0, 0);

    /** Dollars after which the check of the cards of one source makes no further call. */
    public static final BigDecimal CARD_CHECK_STOPS_AT_USD = new BigDecimal("0.05");

    private static final int COST_SCALE = 4;

    private TaskEstimates() {}

    static TaskOption option(AiTask task) {
        return switch (task) {
            case HARD_RULES, COMPANY_BRIEFS, RATING, TRANSLATION -> new TaskOption(task, CostUnit.TYPICAL_RUN, null);
            case CV_REVIEW, CV_FIT -> new TaskOption(task, CostUnit.CALL, null);
            case CARD_CHECK -> new TaskOption(task, CostUnit.SOURCE_RUN, CARD_CHECK_STOPS_AT_USD);
            case REJECTION_CHECK -> new TaskOption(task, null, null);
        };
    }

    /** Dollars by task, without the tasks there are no figures for. */
    static Map<AiTask, BigDecimal> costs(ModelTable table, KnownModel model) {
        StepCosts run = table.costs(model);
        BigDecimal cvCall = table.costOf(model, CV_CALL).setScale(COST_SCALE, RoundingMode.HALF_UP);
        Map<AiTask, BigDecimal> costs = new EnumMap<>(AiTask.class);
        costs.put(AiTask.HARD_RULES, run.filter());
        costs.put(AiTask.COMPANY_BRIEFS, run.briefs());
        costs.put(AiTask.RATING, run.rating());
        costs.put(AiTask.TRANSLATION, run.translation());
        costs.put(AiTask.CV_REVIEW, cvCall);
        costs.put(AiTask.CV_FIT, cvCall);
        return costs;
    }
}
