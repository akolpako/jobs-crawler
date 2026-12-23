package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * The pay of a vacancy as the site gives it: an amount for the time or the work named by {@code mode}. For a mode
 * other than a month the site's {@code from} and {@code to} are its own estimate per month, and the amount the
 * employer named is in {@code perModeFrom} and {@code perModeTo}.
 *
 * @param from     what the employer named; {@code null} when only the upper bound is given
 * @param to       what the employer named; {@code null} when only the lower bound is given
 * @param currency ISO 4217
 * @param mode     what the amount is paid for, as the site writes it
 * @param gross    before taxes; {@code null} when the site does not say
 */
record Compensation(
        @Nullable Long from,
        @Nullable Long to,
        String currency,
        String mode,
        @Nullable Boolean gross) {

    private static final String MONTH = "MONTH";
    private static final int MONTHS = 12;
    /** Codes the site still uses for currencies that were replaced. */
    private static final Map<String, String> REPLACED = Map.of("RUR", "RUB", "BYR", "BYN");

    private static final Map<String, String> PAID_FOR = Map.of(
            MONTH,
            "в месяц",
            "HOUR",
            "в час",
            "SHIFT",
            "за смену",
            "FLY_IN_FLY_OUT",
            "за вахту",
            "SERVICE",
            "за услугу");

    /** The pay of a card or a vacancy page; empty when none is named or its parts are not known. */
    static Optional<Compensation> of(JsonNode vacancy) {
        JsonNode node = Fields.object(vacancy, "compensation");
        String currency = Fields.string(node, "currencyCode");
        String mode = Fields.string(node, "mode");
        if (node == null || currency == null || mode == null) {
            return Optional.empty();
        }
        boolean monthly = MONTH.equals(mode);
        Long from = amount(node, monthly ? "from" : "perModeFrom");
        Long to = amount(node, monthly ? "to" : "perModeTo");
        return from == null && to == null
                ? Optional.empty()
                : Optional.of(new Compensation(
                        from, to, REPLACED.getOrDefault(currency, currency), mode, Fields.flag(node, "gross")));
    }

    /** These facts with the salary per year; pay for anything but a month cannot be brought to a year. */
    static Attrs attrs(JsonNode vacancy) {
        Optional<Compensation> yearly = of(vacancy).filter(Compensation::fitsYear);
        return new Attrs(
                yearly.map(pay -> perYear(pay.from())).orElse(null),
                yearly.map(pay -> perYear(pay.to())).orElse(null),
                yearly.map(Compensation::currency).orElse(null),
                null,
                Fields.workFormats(vacancy),
                Fields.string(vacancy, "employmentForm"));
    }

    /**
     * The pay as a line of the vacancy's text, in the language of the site.
     *
     * @return empty when it is not known what the amount is paid for
     */
    Optional<String> line() {
        String paidFor = PAID_FOR.get(mode);
        if (paidFor == null) {
            return Optional.empty();
        }
        StringBuilder line = new StringBuilder("Зарплата:");
        if (from != null) {
            line.append(" от ").append(from);
        }
        if (to != null) {
            line.append(" до ").append(to);
        }
        line.append(' ').append(currency).append(' ').append(paidFor);
        if (gross != null) {
            line.append(gross ? ", до вычета налогов" : ", на руки");
        }
        return Optional.of(line.toString());
    }

    private boolean fitsYear() {
        return MONTH.equals(mode) && fitsYear(from) && fitsYear(to);
    }

    private static boolean fitsYear(@Nullable Long monthly) {
        return monthly == null || monthly <= Integer.MAX_VALUE / MONTHS;
    }

    private static @Nullable Integer perYear(@Nullable Long monthly) {
        return monthly == null ? null : Math.toIntExact(monthly * MONTHS);
    }

    private static @Nullable Long amount(JsonNode node, String field) {
        Long amount = Fields.whole(node, field);
        return amount == null || amount <= 0 ? null : amount;
    }
}
