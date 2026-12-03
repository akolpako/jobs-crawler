package io.github.akolpako.jobscrawler.domain.tracker;

import io.github.akolpako.jobscrawler.domain.evaluation.SystemFlag;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.Note;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * An application the user sent: what was sent, where and when, and what happened after. It feeds the statistics, the
 * {@link SystemFlag#ALREADY_APPLIED} flag and the skipping of cards already applied to. The status is not stored: it
 * follows from the timeline, so the two cannot disagree. Changes return a new copy.
 *
 * @param id        {@code null} until the application is saved
 * @param companyId {@code null} when the company is not in the database
 * @param vacancyId {@code null} when the user applied outside the pipeline
 * @param link      {@code null} when the posting's address is not known
 * @param appliedAt the day the application was sent; the timeline starts here
 * @param channel   how it was sent, free text; {@code null} when not told
 * @param salary    the salary asked for, free text; {@code null} when not told
 * @param notePath  full path of the user's note; {@code null} when the skill did not name one
 * @param files     the files sent, as full paths on the user's computer; the server never opens them
 * @param events    what happened after sending, by day; events of one day in the order they were recorded
 * @param version   {@code null} until the application is saved
 */
public record Application(
        @Nullable String id,
        String company,
        @Nullable String companyId,
        String role,
        @Nullable String vacancyId,
        @Nullable String link,
        LocalDate appliedAt,
        @Nullable String channel,
        @Nullable String salary,
        @Nullable String notePath,
        List<FileRef> files,
        List<ApplicationEvent> events,
        @Nullable Long version) {

    /** The longest note of an event. */
    public static final int MAX_NOTE = 500;
    /** The longest channel or salary. */
    public static final int MAX_FIELD = 100;
    /** The most events an application keeps, so its document does not grow without end. */
    public static final int MAX_EVENTS = 200;
    /** How a note of the timeline starts when the user wrote to the company after a silence. */
    public static final String FOLLOW_UP_SENT = "Follow-up sent";
    /** The days of silence after which an open application asks for a reminder. */
    public static final int REMINDER_DAYS = 14;

    public Application {
        Texts.requireNonBlank(company, "company");
        Texts.requireNonBlank(role, "role");
        Objects.requireNonNull(appliedAt, "appliedAt");
        files = List.copyOf(files);
        events = List.copyOf(events);
        for (int i = 1; i < events.size(); i++) {
            if (events.get(i).at().isBefore(events.get(i - 1).at())) {
                throw new IllegalArgumentException("Events of application " + id + " are not ordered by day");
            }
        }
    }

    /** The status of the last event that sets one; {@link ApplicationStatus#APPLIED} without such an event. */
    public ApplicationStatus status() {
        return lastStatusChange().map(StatusChange::status).orElse(ApplicationStatus.APPLIED);
    }

    /** The statuses an event may set now; empty when the status is final and only a note is left. */
    public List<ApplicationStatus> nextStatuses() {
        return status().nextStatuses();
    }

    /**
     * The days from the last event, or from sending when there is none, to {@code today}. Empty unless the
     * application is applied or in interview: only they wait for the company. Never below 0: a last event dated
     * after {@code today}, as when the zone of the pipeline changed during the day, counts as today.
     */
    public OptionalInt quietDays(LocalDate today) {
        if (!isWaiting()) {
            return OptionalInt.empty();
        }
        LocalDate last = events.isEmpty() ? appliedAt : events.getLast().at();
        return OptionalInt.of((int) Math.max(0, ChronoUnit.DAYS.between(last, today)));
    }

    /**
     * What a waiting application asks for on day {@code today}: {@link ApplicationReminder#FOLLOW_UP} after
     * {@value #REMINDER_DAYS} days of silence when no note starting {@value #FOLLOW_UP_SENT} was recorded,
     * {@link ApplicationReminder#NO_ANSWER} when such a note is the last event and {@value #REMINDER_DAYS} days old.
     * Empty otherwise, and for any status but applied and interview.
     */
    public Optional<ApplicationReminder> reminder(LocalDate today) {
        OptionalInt quiet = quietDays(today);
        if (quiet.isEmpty() || quiet.getAsInt() < REMINDER_DAYS) {
            return Optional.empty();
        }
        if (!events.isEmpty() && isFollowUp(events.getLast())) {
            return Optional.of(ApplicationReminder.NO_ANSWER);
        }
        if (events.stream().anyMatch(Application::isFollowUp)) {
            return Optional.empty();
        }
        return Optional.of(ApplicationReminder.FOLLOW_UP);
    }

    private boolean isWaiting() {
        ApplicationStatus current = status();
        return current == ApplicationStatus.APPLIED || current == ApplicationStatus.INTERVIEW;
    }

    private static boolean isFollowUp(ApplicationEvent event) {
        return event instanceof Note note && note.text().startsWith(FOLLOW_UP_SENT);
    }

    /**
     * The application with an event recorded on day {@code at}: a {@link StatusChange} with {@code status}, a
     * {@link Note} with {@code note} alone. It goes after every event dated {@code at} or earlier.
     *
     * @param status {@code null} for a note
     * @param note   stripped; blank means none
     * @throws InvalidValueException       when the event has neither status nor note, sets {@code applied}, is
     *                                     dated before sending or after {@code today}, changes the status before the
     *                                     last change, has a note too long, or the timeline is full
     * @throws IllegalTransitionException when the current status cannot become {@code status}
     */
    public Application withEvent(
            LocalDate at, @Nullable ApplicationStatus status, @Nullable String note, LocalDate today) {
        String text = Texts.blankToNull(note);
        ApplicationEvent event = newEvent(at, status, text);
        requireInTimeline(at, today);
        if (text != null && text.codePointCount(0, text.length()) > MAX_NOTE) {
            throw new InvalidValueException("note is longer than " + MAX_NOTE + " characters");
        }
        if (events.size() >= MAX_EVENTS) {
            throw new InvalidValueException("An application keeps at most " + MAX_EVENTS + " events");
        }
        if (status != null) {
            requireTransition(at, status);
        }
        List<ApplicationEvent> next = new ArrayList<>(events);
        int position =
                (int) events.stream().filter(stored -> !stored.at().isAfter(at)).count();
        next.add(position, event);
        return new Application(
                id, company, companyId, role, vacancyId, link, appliedAt, channel, salary, notePath, files, next,
                version);
    }

    /**
     * The application sent on another day.
     *
     * @throws InvalidValueException when the day is after {@code today} or after the first event
     */
    public Application withAppliedAt(LocalDate newAppliedAt, LocalDate today) {
        requireSentBy(newAppliedAt, today);
        if (!events.isEmpty() && newAppliedAt.isAfter(events.getFirst().at())) {
            throw new InvalidValueException("appliedAt cannot be after the first event ("
                    + events.getFirst().at() + ")");
        }
        return new Application(
                id,
                company,
                companyId,
                role,
                vacancyId,
                link,
                newAppliedAt,
                channel,
                salary,
                notePath,
                files,
                events,
                version);
    }

    /**
     * @param newChannel stripped; {@code null} or blank erases the channel
     * @throws InvalidValueException when it is longer than {@value #MAX_FIELD} characters
     */
    public Application withChannel(@Nullable String newChannel) {
        return new Application(
                id,
                company,
                companyId,
                role,
                vacancyId,
                link,
                appliedAt,
                field(newChannel, "channel"),
                salary,
                notePath,
                files,
                events,
                version);
    }

    /**
     * @param newSalary stripped; {@code null} or blank erases the salary
     * @throws InvalidValueException when it is longer than {@value #MAX_FIELD} characters
     */
    public Application withSalary(@Nullable String newSalary) {
        return new Application(
                id,
                company,
                companyId,
                role,
                vacancyId,
                link,
                appliedAt,
                channel,
                field(newSalary, "salary"),
                notePath,
                files,
                events,
                version);
    }

    /**
     * The application with the paths the skill moved its files to, by the rules of a preparation: a note path
     * replaces the stored one and cannot be erased, a list of files replaces the stored list whole.
     *
     * @param newNotePath {@code null} keeps the stored one
     * @param newFiles    empty keeps the stored ones
     * @throws InvalidValueException when the note path is blank
     */
    public Application withPaths(@Nullable String newNotePath, List<FileRef> newFiles) {
        if (newNotePath != null) {
            Texts.requireNonBlank(newNotePath, "notePath");
        }
        return new Application(
                id,
                company,
                companyId,
                role,
                vacancyId,
                link,
                appliedAt,
                channel,
                salary,
                newNotePath == null ? notePath : newNotePath,
                newFiles.isEmpty() ? files : newFiles,
                events,
                version);
    }

    /**
     * Whether a registration describes this application: the same link, or the same company and role sent on the
     * same day, each compared in its normal form.
     *
     * @param otherLink {@code null} when the registration has none
     */
    public boolean isSameAs(
            String otherCompany, String otherRole, @Nullable String otherLink, LocalDate otherAppliedAt) {
        String stored = link;
        if (stored != null
                && otherLink != null
                && SameApplication.link(stored).equals(SameApplication.link(otherLink))) {
            return true;
        }
        return SameApplication.sameKey(company, role, appliedAt)
                .equals(SameApplication.sameKey(otherCompany, otherRole, otherAppliedAt));
    }

    /**
     * The keys under which no second application registered outside the pipeline can be stored:
     * {@code link:<link>} when the link is known and {@code same:<company>|<role>|<day>}. Empty for an application of
     * the pipeline: two vacancies of one company with one role, sent on one day, are two applications.
     */
    public List<String> registrationKeys() {
        if (vacancyId != null) {
            return List.of();
        }
        String sameKey = SameApplication.sameKey(company, role, appliedAt);
        String stored = link;
        return stored == null ? List.of(sameKey) : List.of(SameApplication.linkKey(stored), sameKey);
    }

    /**
     * Refuses a day after {@code today} as the day an application was sent.
     *
     * @throws InvalidValueException when {@code sentAt} is after {@code today}
     */
    public static void requireSentBy(LocalDate sentAt, LocalDate today) {
        if (sentAt.isAfter(today)) {
            throw new InvalidValueException("appliedAt cannot be after today (" + today + ")");
        }
    }

    private static ApplicationEvent newEvent(LocalDate at, @Nullable ApplicationStatus status, @Nullable String text) {
        Objects.requireNonNull(at, "at");
        if (status == ApplicationStatus.APPLIED) {
            throw ApplicationStatus.appliedInEvent();
        }
        if (status != null) {
            return new StatusChange(at, status, text);
        }
        if (text == null) {
            throw new InvalidValueException("An event needs a status or a note");
        }
        return new Note(at, text);
    }

    private void requireInTimeline(LocalDate at, LocalDate today) {
        if (at.isBefore(appliedAt)) {
            throw new InvalidValueException(
                    "An event cannot be dated before the application was sent (" + appliedAt + ")");
        }
        if (at.isAfter(today)) {
            throw new InvalidValueException("An event cannot be dated after today (" + today + ")");
        }
    }

    private void requireTransition(LocalDate at, ApplicationStatus next) {
        LocalDate lastChange = lastStatusChange().map(StatusChange::at).orElse(null);
        if (lastChange != null && at.isBefore(lastChange)) {
            throw new InvalidValueException(
                    "A change of status cannot be dated before the last one (" + lastChange + ")");
        }
        ApplicationStatus current = status();
        if (current.allows(next)) {
            return;
        }
        if (current.isFinal()) {
            throw new IllegalTransitionException("Application '" + id + "' is " + current.key()
                    + ": its status no longer changes, record a note instead");
        }
        throw new IllegalTransitionException(
                "Application '" + id + "' is " + current.key() + " and cannot become " + next.key());
    }

    private Optional<StatusChange> lastStatusChange() {
        for (int i = events.size() - 1; i >= 0; i--) {
            if (events.get(i) instanceof StatusChange change) {
                return Optional.of(change);
            }
        }
        return Optional.empty();
    }

    private static @Nullable String field(@Nullable String value, String name) {
        String stripped = Texts.blankToNull(value);
        if (stripped != null && stripped.codePointCount(0, stripped.length()) > MAX_FIELD) {
            throw new InvalidValueException(name + " is longer than " + MAX_FIELD + " characters");
        }
        return stripped;
    }
}
