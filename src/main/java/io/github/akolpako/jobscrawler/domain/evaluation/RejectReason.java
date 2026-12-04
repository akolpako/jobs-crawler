package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.util.Locale;

/**
 * A reason to reject a vacancy. The reasons are built from the active criteria ({@link Criteria#rejectReasons()}):
 * each hard filter, each minus the agent marks, and {@value #OTHER}. A rejected vacancy stores the key and the label,
 * so its history and the statistics stay readable after the criteria change.
 *
 * @param key   a hard filter key, {@code minus_<n>} or {@value #OTHER}
 * @param label shown in the UI
 */
public record RejectReason(String key, String label) {

    /** The reason that is always there, last, for whatever the criteria do not name. */
    public static final String OTHER = "other";

    /** The key of the reason of minus {@code n} is this prefix and the number. */
    public static final String MINUS_PREFIX = "minus_";

    public RejectReason {
        Texts.requireNonBlank(key, "key");
        Texts.requireNonBlank(label, "label");
    }

    /**
     * The reason {@code other} without words of the user. The UI takes the label {@code Other} as the sign that the
     * user wrote none and shows its own word in the language of the interface, so the label stays English.
     */
    public static RejectReason other() {
        return new RejectReason(OTHER, "Other");
    }

    /** The key of the reason of minus {@code n}. */
    public static String minusKey(int n) {
        return MINUS_PREFIX + n;
    }

    /** Whether a hard filter may not use the key: it is {@value #OTHER} or the key of a minus. */
    public static boolean reserved(String key) {
        return OTHER.equals(key) || key.matches(MINUS_PREFIX + "\\d+");
    }

    /**
     * A label made of a key, for a key without one: {@code office_days} reads {@code Office days}.
     */
    public static String labelOf(String key) {
        String words = key.replace('_', ' ').strip();
        if (words.isEmpty()) {
            return key;
        }
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }
}
