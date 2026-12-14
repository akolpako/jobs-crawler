package io.github.akolpako.jobscrawler.domain.tracker;

import io.github.akolpako.jobscrawler.domain.shared.Message;
import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import io.github.akolpako.jobscrawler.domain.shared.SharedRefusal;
import java.util.Collection;
import java.util.Locale;

/** The name of a status in the user's language, as the interface names it, for a refusal that cites the status. */
public enum ApplicationStatusName implements MessageKey {
    APPLIED,
    INTERVIEW,
    OFFER,
    REJECTED,
    WITHDRAWN,
    NO_RESPONSE;

    @Override
    public String key() {
        return "tracker.status." + name().toLowerCase(Locale.ROOT);
    }

    /** The names of several statuses, one after another, as a value of another message. */
    public static Message listOf(Collection<ApplicationStatus> statuses) {
        return statuses.stream()
                .map(ApplicationStatusName::of)
                .reduce((names, next) -> SharedRefusal.JOINED.with(names, next))
                .orElseThrow(() -> new IllegalArgumentException("No statuses to name"));
    }

    /** The name of the status as a value of another message. */
    public static Message of(ApplicationStatus status) {
        return switch (status) {
            case APPLIED -> APPLIED.with();
            case INTERVIEW -> INTERVIEW.with();
            case OFFER -> OFFER.with();
            case REJECTED -> REJECTED.with();
            case WITHDRAWN -> WITHDRAWN.with();
            case NO_RESPONSE -> NO_RESPONSE.with();
        };
    }
}
