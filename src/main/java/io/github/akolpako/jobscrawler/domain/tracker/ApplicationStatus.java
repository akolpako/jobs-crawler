package io.github.akolpako.jobscrawler.domain.tracker;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Where an application stands. It starts {@link #APPLIED}; every other status comes from an event of its timeline.
 * {@link #REJECTED} and {@link #WITHDRAWN} are final.
 */
public enum ApplicationStatus {
    APPLIED,
    INTERVIEW,
    OFFER,
    REJECTED,
    WITHDRAWN,
    NO_RESPONSE;

    /** The lower-case key clients send and see: {@code no_response}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * The status an event of the timeline sets.
     *
     * @throws InvalidValueException when the key is {@code applied} or unknown
     */
    public static ApplicationStatus ofEvent(String key) {
        ApplicationStatus status = Arrays.stream(values())
                .filter(candidate -> candidate.key().equals(key))
                .findFirst()
                .orElseThrow(() -> new InvalidValueException(TrackerRefusal.UNKNOWN_STATUS.with(key, eventKeys())));
        if (status == APPLIED) {
            throw appliedInEvent();
        }
        return status;
    }

    static InvalidValueException appliedInEvent() {
        return new InvalidValueException(TrackerRefusal.APPLIED_IN_EVENT.with(
                ApplicationStatusName.of(APPLIED), ApplicationStatusName.listOf(eventStatuses())));
    }

    private static List<ApplicationStatus> eventStatuses() {
        return Arrays.stream(values()).filter(status -> status != APPLIED).toList();
    }

    private static String eventKeys() {
        return eventStatuses().stream().map(ApplicationStatus::key).collect(Collectors.joining(", "));
    }

    /** The statuses an event may set now, in the order of the enum; none for a final status. */
    public List<ApplicationStatus> nextStatuses() {
        if (isFinal()) {
            return List.of();
        }
        return Arrays.stream(values())
                .filter(next -> next != APPLIED && allows(next))
                .toList();
    }

    /** Whether an application in this status may record an event that sets {@code next}: the same status included. */
    boolean allows(ApplicationStatus next) {
        if (next == this) {
            return true;
        }
        return switch (this) {
            case APPLIED, INTERVIEW, NO_RESPONSE -> next != APPLIED;
            case OFFER -> next == REJECTED || next == WITHDRAWN;
            case REJECTED, WITHDRAWN -> false;
        };
    }

    boolean isFinal() {
        return this == REJECTED || this == WITHDRAWN;
    }
}
