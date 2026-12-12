package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.Message;
import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import io.github.akolpako.jobscrawler.domain.shared.SharedRefusal;
import java.util.Collection;
import java.util.Locale;

/** The name of a status in the user's language, as the interface names it, for a refusal that cites the status. */
public enum VacancyStatusName implements MessageKey {
    DISCOVERED,
    TITLE_REJECTED,
    FETCHED,
    PASSED,
    FILTERED,
    NEW,
    SHORTLISTED,
    REJECTED,
    PREPARING,
    PREPARED,
    APPLIED,
    CLOSED,
    MERGED;

    @Override
    public String key() {
        return "vacancy.status." + name().toLowerCase(Locale.ROOT);
    }

    /** The names of several statuses, one after another, as a value of another message. */
    public static Message listOf(Collection<VacancyStatus> statuses) {
        return statuses.stream()
                .map(VacancyStatusName::of)
                .reduce((names, next) -> SharedRefusal.JOINED.with(names, next))
                .orElseThrow(() -> new IllegalArgumentException("No statuses to name"));
    }

    /** The name of the status as a value of another message. */
    public static Message of(VacancyStatus status) {
        return switch (status) {
            case DISCOVERED -> DISCOVERED.with();
            case TITLE_REJECTED -> TITLE_REJECTED.with();
            case FETCHED -> FETCHED.with();
            case PASSED -> PASSED.with();
            case FILTERED -> FILTERED.with();
            case NEW -> NEW.with();
            case SHORTLISTED -> SHORTLISTED.with();
            case REJECTED -> REJECTED.with();
            case PREPARING -> PREPARING.with();
            case PREPARED -> PREPARED.with();
            case APPLIED -> APPLIED.with();
            case CLOSED -> CLOSED.with();
            case MERGED -> MERGED.with();
        };
    }
}
