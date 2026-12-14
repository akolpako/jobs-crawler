package io.github.akolpako.jobscrawler.domain.tracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.Note;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ApplicationTest {

    private static final String ID = "application-1";
    private static final String APPLIED_IN_EVENT =
            "Applied is where an application starts; an event takes: Interview, Offer, Rejected, Withdrawn, No answer";
    private static final LocalDate SENT = LocalDate.of(2026, 11, 10);
    private static final LocalDate SCREENING_DAY = LocalDate.of(2026, 11, 14);
    private static final LocalDate INTERVIEW_DAY = LocalDate.of(2026, 11, 18);
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    private static final String COMPANY = "Glärnisch Insurance AG";
    private static final String ROLE = "Senior Java Engineer (m/w/d)";
    private static final String LINK = "https://www.jobs.ch/en/vacancies/detail/example-1/";
    private static final String NOTE_PATH = "/Users/me/vault/CV/applys/Example/Example.md";
    private static final FileRef CV = new FileRef(FileRef.Kind.CV, "/Users/me/vault/CV/applys/Example/cv.pdf");
    private static final FileRef LETTER =
            new FileRef(FileRef.Kind.LETTER, "/Users/me/vault/CV/applys/Example/letter.pdf");

    private static ApplicationFixture sent() {
        return ApplicationFixture.create().withId(ID).withAppliedAt(SENT);
    }

    private static Application in(ApplicationStatus status) {
        if (status == ApplicationStatus.APPLIED) {
            return sent().build();
        }
        return sent().withEvents(new StatusChange(SCREENING_DAY, status, null)).build();
    }

    private static Application withNotes(int count) {
        return sent().withEvents(IntStream.range(0, count)
                        .mapToObj(index -> (ApplicationEvent) new Note(SCREENING_DAY, "Reminder " + index))
                        .toArray(ApplicationEvent[]::new))
                .build();
    }

    @Nested
    class Status {

        @Test
        void status_noEvents_isApplied() {
            Application application = sent().build();

            assertThat(application.status()).isEqualTo(ApplicationStatus.APPLIED);
        }

        @Test
        void status_notesOnly_isApplied() {
            Application application = sent().withEvents(new Note(SCREENING_DAY, "Coding challenge received"))
                    .build();

            assertThat(application.status()).isEqualTo(ApplicationStatus.APPLIED);
        }

        @Test
        void status_noteAfterChange_isOfLastChange() {
            Application application = sent().withEvents(
                            new StatusChange(SCREENING_DAY, ApplicationStatus.INTERVIEW, null),
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.OFFER, "Offer by phone"),
                            new Note(INTERVIEW_DAY, "Asked for a week to think"))
                    .build();

            assertThat(application.status()).isEqualTo(ApplicationStatus.OFFER);
        }

        @Test
        void construct_eventsOutOfOrder_throws() {
            ApplicationFixture fixture =
                    sent().withEvents(new Note(INTERVIEW_DAY, "Second"), new Note(SCREENING_DAY, "First"));

            assertThatThrownBy(fixture::build).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void statusChange_applied_throws() {
            assertThatThrownBy(() -> new StatusChange(SCREENING_DAY, ApplicationStatus.APPLIED, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @ParameterizedTest
        @CsvSource({
            "interview, INTERVIEW",
            "offer, OFFER",
            "rejected, REJECTED",
            "withdrawn, WITHDRAWN",
            "no_response, NO_RESPONSE"
        })
        void ofEvent_eventKey_isStatus(String key, ApplicationStatus expected) {
            assertThat(ApplicationStatus.ofEvent(key)).isEqualTo(expected);
        }

        @Test
        void ofEvent_applied_throws() {
            assertThatThrownBy(() -> ApplicationStatus.ofEvent("applied"))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage(APPLIED_IN_EVENT);
        }

        @Test
        void ofEvent_unknown_throws() {
            assertThatThrownBy(() -> ApplicationStatus.ofEvent("hired"))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Unknown status 'hired', use one of: interview, offer, rejected, withdrawn, "
                            + "no_response");
        }
    }

    @Nested
    class Transitions {

        @ParameterizedTest
        @CsvSource({
            "APPLIED, INTERVIEW",
            "APPLIED, OFFER",
            "APPLIED, REJECTED",
            "APPLIED, WITHDRAWN",
            "APPLIED, NO_RESPONSE",
            "INTERVIEW, INTERVIEW",
            "INTERVIEW, OFFER",
            "INTERVIEW, REJECTED",
            "INTERVIEW, WITHDRAWN",
            "INTERVIEW, NO_RESPONSE",
            "OFFER, OFFER",
            "OFFER, REJECTED",
            "OFFER, WITHDRAWN",
            "NO_RESPONSE, INTERVIEW",
            "NO_RESPONSE, OFFER",
            "NO_RESPONSE, REJECTED",
            "NO_RESPONSE, WITHDRAWN",
            "NO_RESPONSE, NO_RESPONSE",
            "REJECTED, REJECTED",
            "WITHDRAWN, WITHDRAWN"
        })
        void withEvent_allowed_recordsChangeAndSetsStatus(ApplicationStatus current, ApplicationStatus next) {
            Application application = in(current);

            Application changed = application.withEvent(INTERVIEW_DAY, next, "With the line manager", TODAY);

            assertThat(changed.status()).isEqualTo(next);
            assertThat(changed.events())
                    .last()
                    .isEqualTo(new StatusChange(INTERVIEW_DAY, next, "With the line manager"));
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "OFFER | INTERVIEW | Application 'application-1' has the status Offer and cannot change to Interview",
                    "OFFER | NO_RESPONSE | Application 'application-1' has the status Offer and cannot change to No answer",
                    "REJECTED | INTERVIEW | Application 'application-1' is Rejected: its status no longer changes, "
                            + "record a note instead",
                    "REJECTED | OFFER | Application 'application-1' is Rejected: its status no longer changes, "
                            + "record a note instead",
                    "REJECTED | WITHDRAWN | Application 'application-1' is Rejected: its status no longer changes, "
                            + "record a note instead",
                    "REJECTED | NO_RESPONSE | Application 'application-1' is Rejected: its status no longer changes, "
                            + "record a note instead",
                    "WITHDRAWN | INTERVIEW | Application 'application-1' is Withdrawn: its status no longer changes, "
                            + "record a note instead",
                    "WITHDRAWN | OFFER | Application 'application-1' is Withdrawn: its status no longer changes, "
                            + "record a note instead",
                    "WITHDRAWN | REJECTED | Application 'application-1' is Withdrawn: its status no longer changes, "
                            + "record a note instead",
                    "WITHDRAWN | NO_RESPONSE | Application 'application-1' is Withdrawn: its status no longer changes, "
                            + "record a note instead"
                })
        void withEvent_notInTable_throws(ApplicationStatus current, ApplicationStatus next, String message) {
            Application application = in(current);

            assertThatThrownBy(() -> application.withEvent(INTERVIEW_DAY, next, null, TODAY))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage(message);
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "EN | Application 'application-1' has the status Offer and cannot change to No answer",
                    "RU | Отклик «application-1» в статусе Оффер: перейти в статус Нет ответа нельзя",
                    "DE | Bewerbung „application-1“ hat den Status Angebot und kann nicht zu Keine Antwort wechseln"
                })
        void withEvent_notInTable_namesStatusesInLanguage(MainLanguage language, String text) {
            Application application = in(ApplicationStatus.OFFER);

            assertThatThrownBy(() -> application.withEvent(INTERVIEW_DAY, ApplicationStatus.NO_RESPONSE, null, TODAY))
                    .isInstanceOfSatisfying(
                            IllegalTransitionException.class,
                            refusal ->
                                    assertThat(refusal.message().in(language)).isEqualTo(text));
        }

        @ParameterizedTest
        @EnumSource(ApplicationStatus.class)
        void withEvent_applied_throws(ApplicationStatus current) {
            Application application = in(current);

            assertThatThrownBy(() -> application.withEvent(INTERVIEW_DAY, ApplicationStatus.APPLIED, null, TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage(APPLIED_IN_EVENT);
        }

        @ParameterizedTest
        @EnumSource(ApplicationStatus.class)
        void withEvent_noteInAnyStatus_recordsNoteKeepingStatus(ApplicationStatus current) {
            Application application = in(current);

            Application changed = application.withEvent(INTERVIEW_DAY, null, "Sent a thank-you mail", TODAY);

            assertThat(changed.status()).isEqualTo(current);
            assertThat(changed.events()).last().isEqualTo(new Note(INTERVIEW_DAY, "Sent a thank-you mail"));
        }
    }

    @Nested
    class NextStatuses {

        private static final List<ApplicationStatus> ALL_BUT_APPLIED = List.of(
                ApplicationStatus.INTERVIEW,
                ApplicationStatus.OFFER,
                ApplicationStatus.REJECTED,
                ApplicationStatus.WITHDRAWN,
                ApplicationStatus.NO_RESPONSE);

        @ParameterizedTest
        @EnumSource(
                value = ApplicationStatus.class,
                names = {"APPLIED", "INTERVIEW", "NO_RESPONSE"})
        void nextStatuses_notOffered_allButApplied(ApplicationStatus current) {
            Application application = in(current);

            assertThat(application.nextStatuses()).isEqualTo(ALL_BUT_APPLIED);
        }

        @Test
        void nextStatuses_offer_offerRejectedWithdrawn() {
            Application application = in(ApplicationStatus.OFFER);

            assertThat(application.nextStatuses())
                    .containsExactly(ApplicationStatus.OFFER, ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN);
        }

        @ParameterizedTest
        @EnumSource(
                value = ApplicationStatus.class,
                names = {"REJECTED", "WITHDRAWN"})
        void nextStatuses_final_none(ApplicationStatus current) {
            Application application = in(current);

            assertThat(application.nextStatuses()).isEmpty();
        }
    }

    @Nested
    class Reminders {

        private static final LocalDate THIRTEEN_DAYS_AFTER_SENDING = SENT.plusDays(13);
        private static final LocalDate FOURTEEN_DAYS_AFTER_SENDING = SENT.plusDays(14);
        private static final String FOLLOW_UP = "Follow-up sent to the recruiter";

        @Test
        void quietDays_noEvents_countsFromSending() {
            Application application = sent().build();

            assertThat(application.quietDays(TODAY)).hasValue(20);
        }

        @Test
        void quietDays_events_countsFromLast() {
            Application application = sent().withEvents(
                            new StatusChange(SCREENING_DAY, ApplicationStatus.INTERVIEW, null),
                            new Note(INTERVIEW_DAY, "Second round scheduled"))
                    .build();

            assertThat(application.quietDays(TODAY)).hasValue(12);
        }

        @Test
        void quietDays_lastActivityAfterToday_zero() {
            Application application = sent().withEvents(new Note(TODAY.plusDays(1), "Call booked"))
                    .build();

            assertThat(application.quietDays(TODAY)).hasValue(0);
        }

        @ParameterizedTest
        @EnumSource(
                value = ApplicationStatus.class,
                names = {"OFFER", "REJECTED", "WITHDRAWN", "NO_RESPONSE"})
        void quietDaysAndReminder_notWaiting_none(ApplicationStatus current) {
            Application application = in(current);

            assertThat(application.quietDays(TODAY)).isEmpty();
            assertThat(application.reminder(TODAY)).isEmpty();
        }

        @Test
        void reminder_13QuietDays_none() {
            Application application = sent().build();

            assertThat(application.reminder(THIRTEEN_DAYS_AFTER_SENDING)).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(
                value = ApplicationStatus.class,
                names = {"APPLIED", "INTERVIEW"})
        void reminder_14QuietDaysWaiting_followUp(ApplicationStatus current) {
            Application application = in(current);

            assertThat(application.reminder(SCREENING_DAY.plusDays(14))).hasValue(ApplicationReminder.FOLLOW_UP);
        }

        @Test
        void reminder_14DaysAfterFollowUpNote_noAnswer() {
            Application application =
                    sent().withEvents(new Note(SCREENING_DAY, FOLLOW_UP)).build();

            assertThat(application.reminder(SCREENING_DAY.plusDays(14))).hasValue(ApplicationReminder.NO_ANSWER);
        }

        @Test
        void reminder_13DaysAfterFollowUpNote_none() {
            Application application =
                    sent().withEvents(new Note(SCREENING_DAY, FOLLOW_UP)).build();

            assertThat(application.reminder(SCREENING_DAY.plusDays(13))).isEmpty();
        }

        @Test
        void reminder_followUpNoteNotLast_none() {
            Application application = sent().withEvents(
                            new Note(SCREENING_DAY, FOLLOW_UP),
                            new Note(INTERVIEW_DAY, "Recruiter answered: still reviewing"))
                    .build();

            assertThat(application.reminder(INTERVIEW_DAY.plusDays(30))).isEmpty();
        }

        @Test
        void reminder_followUpAsNoteOfStatusChange_followUp() {
            Application application = sent().withEvents(
                            new StatusChange(SCREENING_DAY, ApplicationStatus.INTERVIEW, FOLLOW_UP))
                    .build();

            assertThat(application.reminder(SCREENING_DAY.plusDays(14))).hasValue(ApplicationReminder.FOLLOW_UP);
        }

        @Test
        void reminder_offerWithOldFollowUpNote_none() {
            Application application = sent().withEvents(
                            new StatusChange(SCREENING_DAY, ApplicationStatus.OFFER, null),
                            new Note(SCREENING_DAY, FOLLOW_UP))
                    .build();

            assertThat(application.reminder(SCREENING_DAY.plusDays(30))).isEmpty();
        }

        @Test
        void reminder_14DaysAfterSending_followUp() {
            Application application = sent().build();

            assertThat(application.reminder(FOURTEEN_DAYS_AFTER_SENDING)).hasValue(ApplicationReminder.FOLLOW_UP);
        }
    }

    @Nested
    class Segments {

        @ParameterizedTest
        @CsvSource({
            "APPLIED, OPEN, true",
            "INTERVIEW, OPEN, true",
            "OFFER, OPEN, true",
            "REJECTED, OPEN, false",
            "WITHDRAWN, OPEN, false",
            "NO_RESPONSE, OPEN, false",
            "APPLIED, CLOSED, false",
            "INTERVIEW, CLOSED, false",
            "OFFER, CLOSED, false",
            "REJECTED, CLOSED, true",
            "WITHDRAWN, CLOSED, true",
            "NO_RESPONSE, CLOSED, true",
            "APPLIED, ALL, true",
            "REJECTED, ALL, true",
            "APPLIED, FOLLOW_UP, true",
            "INTERVIEW, FOLLOW_UP, true",
            "OFFER, FOLLOW_UP, false",
            "NO_RESPONSE, FOLLOW_UP, false"
        })
        void includes_silentSinceSecondWeek_byStatus(
                ApplicationStatus status, ApplicationSegment segment, boolean expected) {
            Application application = in(status);

            assertThat(segment.includes(application, TODAY)).isEqualTo(expected);
        }

        @Test
        void includes_followUpWithoutReminder_false() {
            Application application = in(ApplicationStatus.INTERVIEW);

            assertThat(ApplicationSegment.FOLLOW_UP.includes(application, SCREENING_DAY.plusDays(13)))
                    .isFalse();
        }
    }

    @Nested
    class Events {

        @Test
        void withEvent_sameDayAsOthers_goesAfterThem() {
            Application application = sent().withEvents(
                            new Note(SCREENING_DAY, "Screening call"),
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.INTERVIEW, null),
                            new Note(INTERVIEW_DAY, "Asked for references"))
                    .build();

            Application changed =
                    application.withEvent(INTERVIEW_DAY, ApplicationStatus.INTERVIEW, "Second round", TODAY);

            assertThat(changed.events())
                    .containsExactly(
                            new Note(SCREENING_DAY, "Screening call"),
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.INTERVIEW, null),
                            new Note(INTERVIEW_DAY, "Asked for references"),
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.INTERVIEW, "Second round"));
        }

        @Test
        void withEvent_backdatedNote_goesBetweenDays() {
            Application application = sent().withEvents(
                            new Note(SCREENING_DAY, "Screening call"),
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.INTERVIEW, null))
                    .build();

            Application changed = application.withEvent(SCREENING_DAY, null, "Coding challenge received", TODAY);

            assertThat(changed.events())
                    .containsExactly(
                            new Note(SCREENING_DAY, "Screening call"),
                            new Note(SCREENING_DAY, "Coding challenge received"),
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.INTERVIEW, null));
        }

        @Test
        void withEvent_noteWithSpaces_isStripped() {
            Application application = sent().build();

            Application changed = application.withEvent(
                    SCREENING_DAY, ApplicationStatus.REJECTED, "  After the screening: no German  ", TODAY);

            assertThat(changed.events())
                    .containsExactly(new StatusChange(
                            SCREENING_DAY, ApplicationStatus.REJECTED, "After the screening: no German"));
        }

        @Test
        void withEvent_statusWithBlankNote_hasNoNote() {
            Application application = sent().build();

            Application changed = application.withEvent(SCREENING_DAY, ApplicationStatus.NO_RESPONSE, "   ", TODAY);

            assertThat(changed.events())
                    .containsExactly(new StatusChange(SCREENING_DAY, ApplicationStatus.NO_RESPONSE, null));
        }

        @Test
        void withEvent_onSendingDayAndToday_isRecorded() {
            Application application = sent().build();

            Application changed = application
                    .withEvent(SENT, null, "Confirmation mail", TODAY)
                    .withEvent(TODAY, ApplicationStatus.INTERVIEW, null, TODAY);

            assertThat(changed.events())
                    .containsExactly(
                            new Note(SENT, "Confirmation mail"),
                            new StatusChange(TODAY, ApplicationStatus.INTERVIEW, null));
        }

        @Test
        void withEvent_keepsEverythingElse() {
            Application application = sent().withChannel("LinkedIn")
                    .withSalary("140000 CHF")
                    .withNote(NOTE_PATH, CV)
                    .withVersion(3)
                    .build();

            Application changed = application.withEvent(SCREENING_DAY, null, "Screening call", TODAY);

            assertThat(changed)
                    .isEqualTo(sent().withChannel("LinkedIn")
                            .withSalary("140000 CHF")
                            .withNote(NOTE_PATH, CV)
                            .withVersion(3)
                            .withEvents(new Note(SCREENING_DAY, "Screening call"))
                            .build());
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   "})
        void withEvent_neitherStatusNorNote_throws(String note) {
            Application application = sent().build();

            assertThatThrownBy(() -> application.withEvent(SCREENING_DAY, null, note, TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("An event needs a status or a note");
        }

        @Test
        void withEvent_nullNoteNoStatus_throws() {
            Application application = sent().build();

            assertThatThrownBy(() -> application.withEvent(SCREENING_DAY, null, null, TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("An event needs a status or a note");
        }

        @Test
        void withEvent_beforeSending_throws() {
            Application application = sent().build();

            assertThatThrownBy(() -> application.withEvent(SENT.minusDays(1), null, "Too early", TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("An event cannot be dated before the application was sent (2026-11-10)");
        }

        @Test
        void withEvent_afterToday_throws() {
            Application application = sent().build();

            assertThatThrownBy(() -> application.withEvent(TODAY.plusDays(1), ApplicationStatus.INTERVIEW, null, TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("An event cannot be dated after today (2026-11-30)");
        }

        @Test
        void withEvent_changeBeforeLastChange_throws() {
            Application application = sent().withEvents(
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.INTERVIEW, null))
                    .build();

            assertThatThrownBy(() -> application.withEvent(SCREENING_DAY, ApplicationStatus.REJECTED, null, TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("A change of status cannot be dated before the last one (2026-11-18)");
        }

        @Test
        void withEvent_changeOnDayOfLastChange_isRecorded() {
            Application application = sent().withEvents(
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.INTERVIEW, null),
                            new Note(TODAY, "Waiting"))
                    .build();

            Application changed = application.withEvent(INTERVIEW_DAY, ApplicationStatus.REJECTED, null, TODAY);

            assertThat(changed.status()).isEqualTo(ApplicationStatus.REJECTED);
            assertThat(changed.events())
                    .containsExactly(
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.INTERVIEW, null),
                            new StatusChange(INTERVIEW_DAY, ApplicationStatus.REJECTED, null),
                            new Note(TODAY, "Waiting"));
        }

        @Test
        void withEvent_noteOf500Characters_isRecorded() {
            Application application = sent().build();

            Application changed = application.withEvent(SCREENING_DAY, null, "n".repeat(500), TODAY);

            assertThat(changed.events()).containsExactly(new Note(SCREENING_DAY, "n".repeat(500)));
        }

        @Test
        void withEvent_noteOf501Characters_throws() {
            Application application = sent().build();

            assertThatThrownBy(() -> application.withEvent(SCREENING_DAY, null, "n".repeat(501), TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("note is longer than 500 characters");
        }

        @Test
        void withEvent_199Events_recordsTheLast() {
            Application application = withNotes(199);

            Application changed = application.withEvent(TODAY, null, "The last one", TODAY);

            assertThat(changed.events()).hasSize(200);
        }

        @Test
        void withEvent_200Events_throws() {
            Application application = withNotes(200);

            assertThatThrownBy(() -> application.withEvent(TODAY, null, "One too many", TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("An application keeps at most 200 events");
        }
    }

    @Nested
    class SendingFields {

        @Test
        void withAppliedAt_earlier_movesSending() {
            Application application =
                    sent().withEvents(new Note(SCREENING_DAY, "Screening call")).build();

            Application changed = application.withAppliedAt(SENT.minusDays(2), TODAY);

            assertThat(changed.appliedAt()).isEqualTo(LocalDate.of(2026, 11, 8));
        }

        @Test
        void withAppliedAt_dayOfFirstEvent_movesSending() {
            Application application =
                    sent().withEvents(new Note(SCREENING_DAY, "Screening call")).build();

            Application changed = application.withAppliedAt(SCREENING_DAY, TODAY);

            assertThat(changed.appliedAt()).isEqualTo(SCREENING_DAY);
        }

        @Test
        void withAppliedAt_afterFirstEvent_throws() {
            Application application =
                    sent().withEvents(new Note(SCREENING_DAY, "Screening call")).build();

            assertThatThrownBy(() -> application.withAppliedAt(INTERVIEW_DAY, TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("appliedAt cannot be after the first event (2026-11-14)");
        }

        @Test
        void withAppliedAt_afterToday_throws() {
            Application application = sent().build();

            assertThatThrownBy(() -> application.withAppliedAt(TODAY.plusDays(1), TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("appliedAt cannot be after today (2026-11-30)");
        }

        @Test
        void requireSentBy_afterToday_throws() {
            assertThatThrownBy(() -> Application.requireSentBy(TODAY.plusDays(1), TODAY))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("appliedAt cannot be after today (2026-11-30)");
        }

        @Test
        void withChannel_text_isStripped() {
            Application application = sent().build();

            Application changed = application.withChannel("  LinkedIn Easy Apply ");

            assertThat(changed.channel()).isEqualTo("LinkedIn Easy Apply");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "  "})
        void withChannel_blank_erases(String channel) {
            Application application = sent().withChannel("LinkedIn").build();

            Application changed = application.withChannel(channel);

            assertThat(changed.channel()).isNull();
        }

        @Test
        void withChannel_of100Characters_isKept() {
            Application application = sent().build();

            Application changed = application.withChannel("c".repeat(100));

            assertThat(changed.channel()).isEqualTo("c".repeat(100));
        }

        @Test
        void withChannel_of101Characters_throws() {
            Application application = sent().build();

            assertThatThrownBy(() -> application.withChannel("c".repeat(101)))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("channel is longer than 100 characters");
        }

        @Test
        void withSalary_text_isKeptAndChannelStays() {
            Application application = sent().withChannel("LinkedIn").build();

            Application changed = application.withSalary(" 140000 CHF ");

            assertThat(changed)
                    .isEqualTo(sent().withChannel("LinkedIn")
                            .withSalary("140000 CHF")
                            .build());
        }

        @Test
        void withSalary_null_erases() {
            Application application = sent().withSalary("140000 CHF").build();

            Application changed = application.withSalary(null);

            assertThat(changed.salary()).isNull();
        }

        @Test
        void withSalary_of101Characters_throws() {
            Application application = sent().build();

            assertThatThrownBy(() -> application.withSalary("s".repeat(101)))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("salary is longer than 100 characters");
        }

        @Test
        void withPaths_both_replaceStored() {
            Application application =
                    sent().withNote("/Users/me/old/Example.md", CV).build();

            Application changed = application.withPaths(NOTE_PATH, List.of(CV, LETTER));

            assertThat(changed).isEqualTo(sent().withNote(NOTE_PATH, CV, LETTER).build());
        }

        @Test
        void withPaths_nothing_keepsStored() {
            Application application = sent().withNote(NOTE_PATH, CV).build();

            Application changed = application.withPaths(null, List.of());

            assertThat(changed).isEqualTo(sent().withNote(NOTE_PATH, CV).build());
        }

        @Test
        void withPaths_filesOnly_keepsNote() {
            Application application = sent().withNote(NOTE_PATH, CV).build();

            Application changed = application.withPaths(null, List.of(LETTER));

            assertThat(changed).isEqualTo(sent().withNote(NOTE_PATH, LETTER).build());
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "  "})
        void withPaths_blankNotePath_throws(String notePath) {
            Application application = sent().withNote(NOTE_PATH, CV).build();

            assertThatThrownBy(() -> application.withPaths(notePath, List.of()))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("notePath must not be blank");
        }
    }

    @Nested
    class SameAs {

        private static Application stored() {
            return ApplicationFixture.create()
                    .outsidePipeline()
                    .withCompany(COMPANY)
                    .withRole(ROLE)
                    .withLink(LINK)
                    .withAppliedAt(SENT)
                    .build();
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "https://www.jobs.ch/en/vacancies/detail/example-1/",
                    "https://www.jobs.ch/en/vacancies/detail/example-1",
                    "  https://www.jobs.ch/en/vacancies/detail/example-1/  ",
                    "https://www.jobs.ch/en/vacancies/detail/example-1/#apply",
                    "HTTPS://WWW.Jobs.CH/en/vacancies/detail/example-1"
                })
        void isSameAs_sameLinkOtherwiseDifferent_isTrue(String link) {
            Application application = stored();

            assertThat(application.isSameAs("Other AG", "Other role", link, TODAY))
                    .isTrue();
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "https://www.jobs.ch/en/vacancies/detail/example-2/",
                    "https://www.jobs.ch/en/vacancies/detail/example-1/?id=7",
                    "https://www.jobs.ch/EN/vacancies/detail/example-1/",
                    "https://www.jobs.ch/en/vacancies/detail/example-1//"
                })
        void isSameAs_otherLinkOtherwiseDifferent_isFalse(String link) {
            Application application = stored();

            assertThat(application.isSameAs("Other AG", "Other role", link, TODAY))
                    .isFalse();
        }

        @Test
        void isSameAs_queryKept_matchesSameQuery() {
            Application application = ApplicationFixture.create()
                    .outsidePipeline()
                    .withLink("https://careers.example.com/jobs?id=42#top")
                    .build();

            assertThat(application.isSameAs("Other AG", "Other role", "https://Careers.Example.com/jobs?id=42", TODAY))
                    .isTrue();
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "not a link ^ at all | not a link ^ at all | true",
                    "not a link ^ at all | Not a link ^ at all | false",
                    "www.example.com/job/ | www.example.com/job/ | true",
                    "www.example.com/job/ | www.example.com/job | false"
                })
        void isSameAs_linkWithoutHost_comparedAsItIs(String storedLink, String link, boolean expected) {
            Application application = ApplicationFixture.create()
                    .outsidePipeline()
                    .withLink(storedLink)
                    .build();

            assertThat(application.isSameAs("Other AG", "Other role", link, TODAY))
                    .isEqualTo(expected);
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "Glärnisch Insurance AG | Senior Java Engineer (m/w/d)",
                    "glarnisch insurance ag | senior java engineer m w d",
                    "  GLARNISCH-Insurance, AG | Senior Java Engineer – m/w/d ",
                    "Gla\u0308rnisch Insurance AG | Senior Java Engineer (m/w/d)"
                })
        void isSameAs_sameCompanyRoleAndDay_isTrue(String company, String role) {
            Application application = stored();

            assertThat(application.isSameAs(company, role, null, SENT)).isTrue();
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "Glarnisch Insurance | Senior Java Engineer (m/w/d) | 2026-11-10",
                    "Glärnisch Insurance AG | Java Engineer (m/w/d) | 2026-11-10",
                    "Glärnisch Insurance AG | Senior Java Engineer (m/w/d) | 2026-11-11"
                })
        void isSameAs_otherCompanyRoleOrDay_isFalse(String company, String role, LocalDate appliedAt) {
            Application application = stored();

            assertThat(application.isSameAs(company, role, "https://example.com/other", appliedAt))
                    .isFalse();
        }

        @Test
        void isSameAs_storedWithoutLink_comparesCompanyRoleAndDay() {
            Application application = ApplicationFixture.create()
                    .outsidePipeline()
                    .withCompany(COMPANY)
                    .withRole(ROLE)
                    .withAppliedAt(SENT)
                    .build();

            assertThat(application.isSameAs(COMPANY, ROLE, LINK, SENT)).isTrue();
        }

        @Test
        void isSameAs_companySuffix_isAnotherApplication() {
            Application application = ApplicationFixture.create()
                    .outsidePipeline()
                    .withCompany("BRISAGO AG")
                    .withRole(ROLE)
                    .withAppliedAt(SENT)
                    .build();

            assertThat(application.isSameAs("BRISAGO", ROLE, null, SENT)).isFalse();
        }

        @Test
        void registrationKeys_outsidePipelineWithLink_linkAndSame() {
            Application application = stored();

            assertThat(application.registrationKeys())
                    .containsExactly(
                            "link:https://www.jobs.ch/en/vacancies/detail/example-1",
                            "same:glarnisch insurance ag|senior java engineer m w d|2026-11-10");
        }

        @Test
        void registrationKeys_outsidePipelineWithoutLink_sameOnly() {
            Application application = ApplicationFixture.create()
                    .outsidePipeline()
                    .withCompany(COMPANY)
                    .withRole(ROLE)
                    .withAppliedAt(SENT)
                    .build();

            assertThat(application.registrationKeys())
                    .containsExactly("same:glarnisch insurance ag|senior java engineer m w d|2026-11-10");
        }

        @Test
        void registrationKeys_ofPipeline_none() {
            Application application = ApplicationFixture.create()
                    .withCompany(COMPANY)
                    .withRole(ROLE)
                    .build();

            assertThat(application.registrationKeys()).isEmpty();
        }
    }
}
