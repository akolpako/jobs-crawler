package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * The money of a measurement, shared by the calls that run side by side. No call starts once the limit is spent; those
 * under way at that moment are paid on top of it.
 */
final class MeasurementPurse implements MeasuredModel.Purse {

    private final ModelTable prices;
    private final BigDecimal limit;
    private BigDecimal spent = BigDecimal.ZERO;
    private TokenUsage usage = TokenUsage.NONE;
    private int answered;
    private int failed;
    private int refused;

    MeasurementPurse(ModelTable prices, BigDecimal limit) {
        this.prices = prices;
        this.limit = limit;
    }

    @Override
    public synchronized void open(String model) {
        if (spent.compareTo(limit) >= 0) {
            refused++;
            throw new ProviderException(ProviderFailure.BILLING, "The cost limit of the measurement is spent");
        }
    }

    @Override
    public synchronized void paid(String model, TokenUsage used) {
        spent = spent.add(prices.costOfCall(model, used).orElseThrow());
        usage = usage.plus(used);
        answered++;
    }

    @Override
    public synchronized void failed() {
        failed++;
    }

    synchronized List<String> lines() {
        return List.of(
                "Calls answered: %d, failed: %d, not made since the limit was spent: %d"
                        .formatted(answered, failed, refused),
                "Tokens: input %d, output %d, cache write %d, cache read %d"
                        .formatted(usage.input(), usage.output(), usage.cacheWrite(), usage.cacheRead()),
                "Cost: $%s, limit $%s%s"
                        .formatted(
                                spent.setScale(4, RoundingMode.HALF_UP),
                                limit.toPlainString(),
                                failed > 0 ? "; the cost of the failed calls is not known" : ""));
    }
}
