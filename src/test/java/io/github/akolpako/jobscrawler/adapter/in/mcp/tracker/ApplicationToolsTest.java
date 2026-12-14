package io.github.akolpako.jobscrawler.adapter.in.mcp.tracker;

import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationRegistration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.tracker.Registration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TimelineEntry;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TrackApplicationsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.tracker.UnknownApplicationException;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.tracker.DuplicateApplicationException;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@McpSliceTest
class ApplicationToolsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 15);
    private static final LocalDate SENT = LocalDate.of(2026, 11, 10);
    private static final LocalDate INTERVIEWED = LocalDate.of(2026, 11, 12);
    private static final String NOTE = "/Users/me/applys/BRISAGO/BRISAGO.md";
    private static final FileRef CV = new FileRef(FileRef.Kind.CV, "/Users/me/applys/BRISAGO/cv.pdf");

    private static final Application BRISAGO = brisago().build();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TrackApplicationsUseCase applications;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    private static ApplicationFixture brisago() {
        return ApplicationFixture.create()
                .withId("a1")
                .withCompany("BRISAGO")
                .withRole("Senior Software Engineer")
                .outsidePipeline()
                .withAppliedAt(SENT)
                .withVersion(3);
    }

    private static Application in(ApplicationStatus status) {
        return brisago()
                .withEvents(new ApplicationEvent.StatusChange(INTERVIEWED, status, null))
                .build();
    }

    private static ApplicationUpdate eventOnly(ApplicationStatus status) {
        return new ApplicationUpdate(new TimelineEntry(null, status, null), null, null, null, null, List.of());
    }

    @Nested
    class Listing {

        @Test
        void list_silentFor26Days_returnsFollowUpAndQuietDays() {
            given(applications.list())
                    .willReturn(List.of(
                            brisago().withAppliedAt(LocalDate.of(2026, 10, 20)).build()));

            ToolCallAssert.assertThat(mcp.call("applications_list")).containsJson("""
                    [{"status": "applied", "reminder": "follow_up", "quietDays": 26}]""");
        }

        @Test
        void list_rejected_leavesOutReminderAndQuietDays() {
            given(applications.list()).willReturn(List.of(in(ApplicationStatus.REJECTED)));

            ToolCallAssert.assertThat(mcp.call("applications_list")).isJson("""
                    [{"id": "a1", "company": "BRISAGO", "role": "Senior Software Engineer", "appliedAt": "2026-11-10",
                      "status": "rejected", "events": [{"at": "2026-11-12", "status": "rejected"}], "files": []}]""");
        }

        @Test
        void list_applications_returnsThemWithoutVersionOrNulls() {
            given(applications.list())
                    .willReturn(List.of(ApplicationFixture.create()
                            .withId("application-1")
                            .withVacancyId("v1")
                            .withLink("https://example.org/job")
                            .withVersion(4)
                            .build()));

            ToolCallAssert.assertThat(mcp.call("applications_list")).isJson("""
                    [{"id": "application-1", "company": "Example Post AG", "companyId": "company-1",
                      "role": "Senior Java Engineer", "vacancyId": "v1", "link": "https://example.org/job",
                      "appliedAt": "2026-11-10", "status": "applied", "events": [], "files": [], "quietDays": 5}]""");
        }

        @Test
        void list_withTimelineAndPaths_returnsThem() {
            given(applications.list())
                    .willReturn(List.of(brisago()
                            .withChannel("LinkedIn")
                            .withSalary("140000 CHF")
                            .withNote(NOTE, CV)
                            .withEvents(
                                    new ApplicationEvent.StatusChange(
                                            INTERVIEWED, ApplicationStatus.INTERVIEW, "First interview"),
                                    new ApplicationEvent.Note(INTERVIEWED, "Test task received"))
                            .build()));

            ToolCallAssert.assertThat(mcp.call("applications_list")).isJson("""
                    [{"id": "a1", "company": "BRISAGO", "role": "Senior Software Engineer", "appliedAt": "2026-11-10",
                      "status": "interview",
                      "events": [{"at": "2026-11-12", "status": "interview", "note": "First interview"},
                                 {"at": "2026-11-12", "note": "Test task received"}],
                      "channel": "LinkedIn", "salary": "140000 CHF", "notePath": "%s",
                      "files": [{"kind": "cv", "path": "%s"}], "quietDays": 3}]""".formatted(NOTE, CV.path()));
        }
    }

    @Nested
    class Registering {

        @Test
        void register_withoutDate_registersForToday() {
            Application stored = ApplicationFixture.create()
                    .withId("application-2")
                    .withCompany("BRISAGO")
                    .outsidePipeline()
                    .withAppliedAt(TODAY)
                    .build();
            given(applications.register(new ApplicationRegistration(
                            "BRISAGO", "Senior Java Engineer", null, null, null, null, null, List.of())))
                    .willReturn(new Registration(stored, false));

            ToolCallAssert.assertThat(mcp.call(
                            "application_register", Map.of("company", "BRISAGO", "role", "Senior Java Engineer")))
                    .isJson("""
                    {"id": "application-2", "company": "BRISAGO", "role": "Senior Java Engineer",
                     "appliedAt": "2026-11-15", "status": "applied", "events": [], "files": [], "quietDays": 0,
                     "alreadyRegistered": false}""");
        }

        @Test
        void register_everyField_isPassedOn() {
            Application stored = brisago()
                    .withLink("https://example.org/job")
                    .withChannel("LinkedIn")
                    .withSalary("140000 CHF")
                    .withNote(NOTE, CV)
                    .build();
            given(applications.register(new ApplicationRegistration(
                            "BRISAGO",
                            "Senior Software Engineer",
                            "https://example.org/job",
                            SENT,
                            "LinkedIn",
                            "140000 CHF",
                            NOTE,
                            List.of(CV))))
                    .willReturn(new Registration(stored, false));

            ToolCallAssert.assertThat(mcp.call(
                            "application_register",
                            Map.of(
                                    "company",
                                    "BRISAGO",
                                    "role",
                                    "Senior Software Engineer",
                                    "link",
                                    "https://example.org/job",
                                    "appliedAt",
                                    "2026-11-10",
                                    "channel",
                                    "LinkedIn",
                                    "salary",
                                    "140000 CHF",
                                    "notePath",
                                    NOTE,
                                    "files",
                                    List.of(Map.of("kind", "cv", "path", CV.path())))))
                    .containsJson("""
                    {"id": "a1", "channel": "LinkedIn", "salary": "140000 CHF", "notePath": "%s",
                     "files": [{"kind": "cv", "path": "%s"}], "alreadyRegistered": false}""".formatted(NOTE, CV.path()));
        }

        @Test
        void register_blankOptionalFields_areLeftOut() {
            given(applications.register(new ApplicationRegistration(
                            "BRISAGO", "Senior Software Engineer", null, null, null, null, null, List.of())))
                    .willReturn(new Registration(BRISAGO, false));

            ToolCallAssert.assertThat(mcp.call(
                            "application_register",
                            Map.of(
                                    "company",
                                    "BRISAGO",
                                    "role",
                                    "Senior Software Engineer",
                                    "link",
                                    " ",
                                    "appliedAt",
                                    "",
                                    "channel",
                                    " ",
                                    "salary",
                                    "",
                                    "notePath",
                                    " ")))
                    .containsJson("{\"id\": \"a1\", \"alreadyRegistered\": false}");
        }

        @Test
        void register_storedAlready_answersItAsAlreadyRegistered() {
            given(applications.register(new ApplicationRegistration(
                            "BRISAGO", "Senior Software Engineer", null, null, "LinkedIn", null, null, List.of())))
                    .willReturn(new Registration(BRISAGO, true));

            ToolCallAssert.assertThat(mcp.call(
                            "application_register",
                            Map.of("company", "BRISAGO", "role", "Senior Software Engineer", "channel", "LinkedIn")))
                    .isJson("""
                    {"id": "a1", "company": "BRISAGO", "role": "Senior Software Engineer", "appliedAt": "2026-11-10",
                     "status": "applied", "events": [], "files": [], "quietDays": 5, "alreadyRegistered": true}""");
        }

        @Test
        void register_blankCompany_answersError() {
            ToolCallAssert.assertThat(mcp.call("application_register", Map.of("company", " ", "role", "Engineer")))
                    .isError("company und role dürfen nicht leer sein");
        }

        @Test
        void register_dayAfterToday_answersError() {
            given(applications.register(new ApplicationRegistration(
                            "BRISAGO", "Engineer", null, TODAY.plusDays(1), null, null, null, List.of())))
                    .willThrow(catchThrowable(() -> Application.requireSentBy(TODAY.plusDays(1), TODAY)));

            ToolCallAssert.assertThat(mcp.call(
                            "application_register",
                            Map.of("company", "BRISAGO", "role", "Engineer", "appliedAt", "2026-11-16")))
                    .isError("appliedAt darf nicht nach heute liegen (2026-11-15)");
        }
    }

    @Nested
    class Updating {

        @Test
        void update_everyField_isPassedOnWithoutVersion() {
            ApplicationUpdate update = new ApplicationUpdate(
                    new TimelineEntry(INTERVIEWED, ApplicationStatus.INTERVIEW, "First interview"),
                    SENT,
                    "LinkedIn",
                    "140000 CHF",
                    NOTE,
                    List.of(CV));
            given(applications.update("a1", update, null)).willReturn(in(ApplicationStatus.INTERVIEW));

            ToolCallAssert.assertThat(mcp.call(
                            "application_update",
                            Map.of(
                                    "id",
                                    "a1",
                                    "status",
                                    "interview",
                                    "note",
                                    "First interview",
                                    "at",
                                    "2026-11-12",
                                    "appliedAt",
                                    "2026-11-10",
                                    "channel",
                                    "LinkedIn",
                                    "salary",
                                    "140000 CHF",
                                    "notePath",
                                    NOTE,
                                    "files",
                                    List.of(Map.of("kind", "cv", "path", CV.path())))))
                    .isJson("""
                    {"id": "a1", "company": "BRISAGO", "role": "Senior Software Engineer", "appliedAt": "2026-11-10",
                     "status": "interview", "events": [{"at": "2026-11-12", "status": "interview"}],
                     "files": [], "quietDays": 3}""");
        }

        @Test
        void update_noteAlone_recordsNoteForToday() {
            ApplicationUpdate update = new ApplicationUpdate(
                    new TimelineEntry(null, null, "Test task received"), null, null, null, null, List.of());
            given(applications.update("a1", update, null)).willReturn(BRISAGO);

            ToolCallAssert.assertThat(
                            mcp.call("application_update", Map.of("id", "a1", "note", " Test task received ")))
                    .containsJson("{\"id\": \"a1\"}");
        }

        @Test
        void update_blankStrings_keepStoredValues() {
            ApplicationUpdate update = eventOnly(ApplicationStatus.OFFER);
            given(applications.update("a1", update, null)).willReturn(in(ApplicationStatus.OFFER));

            ToolCallAssert.assertThat(mcp.call(
                            "application_update",
                            Map.of(
                                    "id",
                                    "a1",
                                    "status",
                                    "offer",
                                    "note",
                                    " ",
                                    "at",
                                    "",
                                    "appliedAt",
                                    " ",
                                    "channel",
                                    "",
                                    "salary",
                                    " ",
                                    "notePath",
                                    "",
                                    "files",
                                    List.of())))
                    .containsJson("{\"status\": \"offer\"}");
        }

        @Test
        void update_lostToAnotherWriteEveryTime_answersConflict() {
            given(applications.update("a1", eventOnly(ApplicationStatus.INTERVIEW), null))
                    .willThrow(new ConcurrentUpdateException(StoreRefusal.APPLICATION_CHANGED.with("a1")));

            ToolCallAssert.assertThat(mcp.call("application_update", Map.of("id", "a1", "status", "interview")))
                    .isError("Die Bewerbung a1 wurde seit dem Lesen geändert oder ist weg");
        }

        @ParameterizedTest
        @MethodSource("invalidArguments")
        void update_invalidArguments_answersErrorWithoutCall(Map<String, ?> arguments, String message) {
            ToolCallAssert.assertThat(mcp.call("application_update", arguments)).isError(message);

            verifyNoInteractions(applications);
        }

        static Stream<Arguments> invalidArguments() {
            return Stream.of(
                    Arguments.of(
                            Map.of("id", "a1"),
                            "Nichts zu ändern: senden Sie event, appliedAt, channel, salary, notePath oder files"),
                    Arguments.of(
                            Map.of("id", "a1", "channel", " ", "salary", ""),
                            "Nichts zu ändern: senden Sie event, appliedAt, channel, salary, notePath oder files"),
                    Arguments.of(
                            Map.of("id", "a1", "status", "applied"),
                            "Beworben ist der Beginn einer Bewerbung; ein Ereignis nimmt: Gespräch, Angebot, Absage, "
                                    + "Zurückgezogen, Keine Antwort"),
                    Arguments.of(
                            Map.of("id", "a1", "status", "hired"),
                            "Unbekannter Status „hired“, erlaubt sind: interview, offer, rejected, "
                                    + "withdrawn, no_response"),
                    Arguments.of(
                            Map.of("id", "a1", "note", "Call", "at", "12.11.2026"),
                            "at muss ein ISO-Datum wie 2026-11-15 sein"),
                    Arguments.of(
                            Map.of("id", "a1", "appliedAt", "yesterday"),
                            "appliedAt muss ein ISO-Datum wie 2026-11-15 sein"),
                    Arguments.of(
                            Map.of("id", "a1", "files", List.of(Map.of("kind", "photo", "path", CV.path()))),
                            "Unbekannter Wert für kind: „photo“, erwartet einer von [cv, letter, other]"),
                    Arguments.of(
                            Map.of("id", "a1", "files", List.of(Map.of("kind", "cv", "path", " "))),
                            "path darf nicht leer sein"));
        }

        @ParameterizedTest
        @MethodSource("refusals")
        void update_refused_answersItsText(Throwable refusal, String message) {
            given(applications.update("a1", eventOnly(ApplicationStatus.INTERVIEW), null))
                    .willThrow(refusal);

            ToolCallAssert.assertThat(mcp.call("application_update", Map.of("id", "a1", "status", "interview")))
                    .isError(message);
        }

        static Stream<Arguments> refusals() {
            return Stream.of(
                    Arguments.of(
                            catchThrowable(() -> BRISAGO.withEvent(TODAY, null, " ", TODAY)),
                            "Ein Ereignis braucht einen Status oder eine Notiz"),
                    Arguments.of(
                            catchThrowable(() ->
                                    BRISAGO.withEvent(SENT.minusDays(1), ApplicationStatus.INTERVIEW, null, TODAY)),
                            "Ein Ereignis darf nicht vor dem Versand der Bewerbung liegen (2026-11-10)"),
                    Arguments.of(
                            catchThrowable(() ->
                                    BRISAGO.withEvent(TODAY.plusDays(1), ApplicationStatus.INTERVIEW, null, TODAY)),
                            "Ein Ereignis darf nicht nach heute liegen (2026-11-15)"),
                    Arguments.of(
                            catchThrowable(() -> in(ApplicationStatus.INTERVIEW)
                                    .withEvent(INTERVIEWED.minusDays(1), ApplicationStatus.OFFER, null, TODAY)),
                            "Ein Statuswechsel darf nicht vor dem letzten liegen (2026-11-12)"),
                    Arguments.of(
                            catchThrowable(() -> BRISAGO.withAppliedAt(TODAY.plusDays(1), TODAY)),
                            "appliedAt darf nicht nach heute liegen (2026-11-15)"),
                    Arguments.of(
                            catchThrowable(() -> in(ApplicationStatus.INTERVIEW).withAppliedAt(TODAY, TODAY)),
                            "appliedAt darf nicht nach dem ersten Ereignis liegen (2026-11-12)"),
                    Arguments.of(
                            catchThrowable(() -> BRISAGO.withEvent(TODAY, null, "n".repeat(501), TODAY)),
                            "note ist länger als erlaubt, Zeichen höchstens: 500"),
                    Arguments.of(
                            catchThrowable(() -> BRISAGO.withChannel("c".repeat(101))),
                            "channel ist länger als erlaubt, Zeichen höchstens: 100"),
                    Arguments.of(
                            catchThrowable(() -> BRISAGO.withSalary("s".repeat(101))),
                            "salary ist länger als erlaubt, Zeichen höchstens: 100"),
                    Arguments.of(
                            catchThrowable(() -> brisago()
                                    .withFullTimeline(INTERVIEWED)
                                    .build()
                                    .withEvent(TODAY, null, "One more", TODAY)),
                            "Ereignisse einer Bewerbung höchstens: 200"),
                    Arguments.of(
                            catchThrowable(() -> in(ApplicationStatus.OFFER)
                                    .withEvent(TODAY, ApplicationStatus.INTERVIEW, null, TODAY)),
                            "Bewerbung „a1“ hat den Status Angebot und kann nicht zu Gespräch wechseln"),
                    Arguments.of(
                            catchThrowable(() -> in(ApplicationStatus.WITHDRAWN)
                                    .withEvent(TODAY, ApplicationStatus.INTERVIEW, null, TODAY)),
                            "Bewerbung „a1“ hat den Status Zurückgezogen: er ändert sich nicht mehr, halten Sie stattdessen eine "
                                    + "Notiz fest"),
                    Arguments.of(
                            DuplicateApplicationException.of(BRISAGO),
                            "Eine andere Bewerbung bei BRISAGO als Senior Software Engineer vom 2026-11-10 ist "
                                    + "bereits gespeichert"),
                    Arguments.of(new UnknownApplicationException("a1"), "Unbekannte Bewerbung „a1“"),
                    Arguments.of(new UnknownVacancyException("vacancy-1"), "Unbekannte Stelle „vacancy-1“"));
        }
    }
}
