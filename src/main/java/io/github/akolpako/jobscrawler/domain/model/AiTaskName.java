package io.github.akolpako.jobscrawler.domain.model;

import io.github.akolpako.jobscrawler.domain.shared.Message;
import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;
import java.util.Optional;

/** The name of an AI task in the user's language, for a refusal that names the task. */
public enum AiTaskName implements MessageKey {
    CARD_CHECK,
    HARD_RULES,
    REJECTION_CHECK,
    COMPANY_BRIEFS,
    RATING,
    TRANSLATION,
    CV_REVIEW,
    CV_FIT;

    @Override
    public String key() {
        return "model.task." + name().toLowerCase(Locale.ROOT);
    }

    /** The name of the task as a value of another message. */
    public static Message of(AiTask task) {
        return switch (task) {
            case CARD_CHECK -> CARD_CHECK.with();
            case HARD_RULES -> HARD_RULES.with();
            case REJECTION_CHECK -> REJECTION_CHECK.with();
            case COMPANY_BRIEFS -> COMPANY_BRIEFS.with();
            case RATING -> RATING.with();
            case TRANSLATION -> TRANSLATION.with();
            case CV_REVIEW -> CV_REVIEW.with();
            case CV_FIT -> CV_FIT.with();
        };
    }

    /** The task a message names; empty when it names none. */
    public static Optional<AiTask> in(Message message) {
        return message.args().stream()
                .filter(Message.class::isInstance)
                .map(arg -> ((Message) arg).key())
                .filter(AiTaskName.class::isInstance)
                .map(key -> AiTask.valueOf(((AiTaskName) key).name()))
                .findFirst();
    }
}
