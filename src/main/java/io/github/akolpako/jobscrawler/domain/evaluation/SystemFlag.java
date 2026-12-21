package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.company.Company;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Flags the server sets on a vacancy, next to the flags of the criteria. They show in the digest and give no
 * minus.
 */
public enum SystemFlag {
    /** The user already applied to the company. */
    ALREADY_APPLIED("Already applied to this company"),
    /** The filter rejected the vacancy with a quote that is not in the text, so the rejection did not count. */
    QUOTE_NOT_FOUND("Rejection quote not found in the text"),
    /**
     * The filter rejected the vacancy by a rule with countries on a quote of its city, but every place of the vacancy
     * lies in those countries, so the rejection did not count.
     */
    PLACE_IN_ALLOWED_COUNTRY("Rejection by a place in an allowed country"),
    /** The company asked to wait before applying again ({@link Company#reapplyAfter()}). */
    REAPPLY_WAIT("Too early to apply to this company again");

    private final String label;

    SystemFlag(String label) {
        this.label = label;
    }

    /** The key stored in {@code flags}, for example {@code already_applied}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** What the review shows; the same for every user, unlike the labels of the criteria flags. */
    public String label() {
        return label;
    }

    /** The flag with this key; empty for a key of the criteria flags. */
    public static Optional<SystemFlag> byKey(String key) {
        return Arrays.stream(values()).filter(flag -> flag.key().equals(key)).findFirst();
    }

    public static boolean isSystem(String key) {
        return Arrays.stream(values()).anyMatch(flag -> flag.key().equals(key));
    }
}
