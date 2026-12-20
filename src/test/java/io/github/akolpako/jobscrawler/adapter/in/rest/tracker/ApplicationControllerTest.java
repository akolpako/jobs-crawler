package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.fake.FixedCalendar;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationAnchor;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationPage;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationQuery;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationRegistration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.tracker.Registration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TimelineEntry;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TrackApplicationsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.tracker.UnknownApplicationException;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.tracker.DuplicateApplicationException;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationReminder;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationSegment;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;

@RestSliceTest
class ApplicationControllerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final Instant NOON_1_DEC_ZURICH = Instant.parse("2026-12-01T11:00:00Z");
    private static final LocalDate SENT = LocalDate.of(2026, 11, 10);
    private static final LocalDate INTERVIEWED = LocalDate.of(2026, 11, 20);
    private static final FileRef CV = new FileRef(FileRef.Kind.CV, "/Users/me/applys/BRISAGO/cv.pdf");

    private static final Application BRISAGO = brisago().build();

    private static final ApplicationUpdate INTERVIEW_TODAY = new ApplicationUpdate(
            new TimelineEntry(null, ApplicationStatus.INTERVIEW, null), null, null, null, null, List.of());

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private PipelineCalendar calendar;

    @Autowired
    private TrackApplicationsUseCase applications;

    @Autowired
    private QueryCompaniesUseCase companies;

    private static ApplicationFixture brisago() {
        return ApplicationFixture.create()
                .withId("a1")
                .withCompany("BRISAGO")
                .withCompanyId("c1")
                .withRole("Senior Software Engineer")
                .withoutVacancyId()
                .withLink("https://example.com/job")
                .withAppliedAt(SENT)
                .withNote("/Users/me/applys/BRISAGO/note.md", CV)
                .withVersion(3);
    }

    private static Application in(ApplicationStatus status) {
        return brisago()
                .withEvents(new ApplicationEvent.StatusChange(INTERVIEWED, status, null))
                .build();
    }

    private static Application withFullTimeline() {
        return brisago().withFullTimeline(INTERVIEWED).build();
    }

    private static Throwable refusalOf(ThrowingCallable change) {
        return catchThrowable(change);
    }

    private MockMvcRequestBuilder patch(String body) {
        return mvc.patch()
                .uri("/api/applications/a1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private MockMvcRequestBuilder post(String body) {
        return mvc.post()
                .uri("/api/applications")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private static ApplicationPage pageOf(Application application, @Nullable String search, @Nullable String selected) {
        return new ApplicationPage(
                new ResultPage<>(List.of(application), new Paging(0, 50), 1),
                ApplicationSegment.OPEN,
                search,
                selected,
                Map.of(
                        ApplicationSegment.OPEN,
                        1L,
                        ApplicationSegment.FOLLOW_UP,
                        1L,
                        ApplicationSegment.CLOSED,
                        2L,
                        ApplicationSegment.ALL,
                        3L),
                Map.of(ApplicationReminder.NO_ANSWER, 1L),
                1,
                Map.of(ApplicationStatus.APPLIED, 1L, ApplicationStatus.REJECTED, 2L));
    }

    @BeforeEach
    void standTheCalendar() {
        new FixedCalendar(NOON_1_DEC_ZURICH, FixedCalendar.ZURICH).stub(calendar);
    }

    @Nested
    class Listing {

        @Test
        void list_companyRenamed_namesTheCompanyRecord() {
            given(applications.page(any())).willReturn(pageOf(BRISAGO, null, null));
            given(companies.namesOf(Set.of("c1"))).willReturn(Map.of("c1", "Gelbe Post AG"));

            assertThat(mvc.get().uri("/api/applications"))
                    .hasStatusOk()
                    .bodyJson()
                    .isLenientlyEqualTo("""
                    {"items": [{"id": "a1", "company": "Gelbe Post AG", "companyId": "c1"}]}""");
        }

        @Test
        void list_stored_returnsPageWithNumbers() {
            Application interviewed = brisago()
                    .withChannel("LinkedIn")
                    .withSalary("140000 CHF")
                    .withEvents(
                            new ApplicationEvent.StatusChange(
                                    INTERVIEWED, ApplicationStatus.INTERVIEW, "First interview"),
                            new ApplicationEvent.Note(INTERVIEWED, "Test task received"))
                    .build();
            given(applications.page(any())).willReturn(pageOf(interviewed, null, null));

            assertThat(mvc.get().uri("/api/applications"))
                    .hasStatusOk()
                    .bodyJson()
                    .isStrictlyEqualTo("""
                    {"items": [{"id": "a1", "company": "BRISAGO", "companyId": "c1",
                      "role": "Senior Software Engineer",
                      "vacancyId": null, "link": "https://example.com/job", "appliedAt": "2026-11-10",
                      "status": "interview",
                      "events": [{"at": "2026-11-20", "status": "interview", "note": "First interview"},
                                 {"at": "2026-11-20", "status": null, "note": "Test task received"}],
                      "channel": "LinkedIn", "salary": "140000 CHF",
                      "notePath": "/Users/me/applys/BRISAGO/note.md",
                      "files": [{"kind": "cv", "path": "/Users/me/applys/BRISAGO/cv.pdf"}],
                      "version": 3,
                      "nextStatuses": ["interview", "offer", "rejected", "withdrawn", "no_response"],
                      "reminder": null, "quietDays": 11}],
                     "page": 0, "size": 50, "total": 1,
                     "segment": "open", "q": null, "selected": null,
                     "counts": {"open": 1, "follow_up": 1, "closed": 2, "all": 3},
                     "reminders": {"follow_up": 0, "no_answer": 1},
                     "metrics": {"sentThisMonth": 1,
                       "statuses": {"applied": 1, "interview": 0, "offer": 0, "rejected": 2, "withdrawn": 0,
                                    "no_response": 0}}}""");
        }

        @Test
        void list_noParameters_firstPageOfAll() {
            given(applications.page(any())).willReturn(pageOf(BRISAGO, null, null));

            mvc.get().uri("/api/applications").exchange();

            verify(applications).page(new ApplicationQuery(ApplicationSegment.ALL, null, new Paging(0, 50), null));
        }

        @Test
        void list_parameters_passedOn() {
            given(applications.page(any())).willReturn(pageOf(BRISAGO, "brisago", null));

            mvc.get()
                    .uri("/api/applications?segment=follow_up&q=brisago&page=2")
                    .exchange();

            verify(applications)
                    .page(new ApplicationQuery(ApplicationSegment.FOLLOW_UP, "brisago", new Paging(2, 50), null));
        }

        @Test
        void list_around_passedOnAndSelected() {
            given(applications.page(any())).willReturn(pageOf(BRISAGO, null, "a1"));

            assertThat(mvc.get().uri("/api/applications?around=a1&page=3"))
                    .hasStatusOk()
                    .bodyJson()
                    .isLenientlyEqualTo("""
                            {"selected": "a1", "items": [{"id": "a1"}]}""");
            verify(applications)
                    .page(new ApplicationQuery(
                            ApplicationSegment.ALL, null, new Paging(3, 50), new ApplicationAnchor.ById("a1")));
        }

        @Test
        void list_aroundVacancy_passedOn() {
            given(applications.page(any())).willReturn(pageOf(BRISAGO, null, "a1"));

            mvc.get().uri("/api/applications?aroundVacancy=v1").exchange();

            verify(applications)
                    .page(new ApplicationQuery(
                            ApplicationSegment.ALL, null, new Paging(0, 50), new ApplicationAnchor.ByVacancy("v1")));
        }

        @ParameterizedTest
        @CsvSource(
                delimiter = '|',
                value = {
                    "segment=waiting | Unknown segment 'waiting'",
                    "page=-1 | page must not be negative",
                    "around=a1&aroundVacancy=v1 | around and aroundVacancy cannot be given together"
                })
        void list_wrongParameters_badRequest(String parameters, String detail) {
            ProblemAssert.assertThat(mvc.get().uri("/api/applications?" + parameters))
                    .isProblem(HttpStatus.BAD_REQUEST, detail);
            verifyNoInteractions(applications);
        }
    }

    @Nested
    class Rules {

        @Test
        void list_silentSinceSending_returnsFollowUpAndQuietDays() {
            given(applications.page(any())).willReturn(pageOf(BRISAGO, null, null));

            assertThat(mvc.get().uri("/api/applications"))
                    .hasStatusOk()
                    .bodyJson()
                    .isLenientlyEqualTo("""
                    {"items": [{"nextStatuses": ["interview", "offer", "rejected", "withdrawn", "no_response"],
                      "reminder": "follow_up", "quietDays": 21}]}""");
        }

        @Test
        void list_rejected_returnsNoNextStatusesNoReminderNoQuietDays() {
            given(applications.page(any())).willReturn(pageOf(in(ApplicationStatus.REJECTED), null, null));

            assertThat(mvc.get().uri("/api/applications"))
                    .hasStatusOk()
                    .bodyJson()
                    .isLenientlyEqualTo("""
                    {"items": [{"nextStatuses": [], "reminder": null, "quietDays": null}]}""");
        }

        @Test
        void register_new_returnsRules() {
            given(applications.register(new ApplicationRegistration(
                            "BRISAGO", "Senior Software Engineer", null, SENT, null, null, null, List.of())))
                    .willReturn(new Registration(BRISAGO, false));

            assertThat(post("""
                    {"company": "BRISAGO", "role": "Senior Software Engineer", "appliedAt": "2026-11-10"}""")).hasStatus(HttpStatus.CREATED).bodyJson().isLenientlyEqualTo("""
                            {"nextStatuses": ["interview", "offer", "rejected", "withdrawn", "no_response"],
                             "reminder": "follow_up", "quietDays": 21}""");
        }

        @Test
        void update_toOffer_returnsRulesOfOffer() {
            given(applications.update("a1", INTERVIEW_TODAY, 3L)).willReturn(in(ApplicationStatus.OFFER));

            assertThat(patch("""
                    {"version": 3, "event": {"status": "interview"}}""")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                            {"nextStatuses": ["offer", "rejected", "withdrawn"], "reminder": null,
                             "quietDays": null}""");
        }
    }

    @Nested
    class Register {

        @Test
        void register_new_returnsCreated() {
            given(applications.register(new ApplicationRegistration(
                            "BRISAGO",
                            "Senior Software Engineer",
                            null,
                            SENT,
                            "LinkedIn",
                            "140000 CHF",
                            "/Users/me/applys/BRISAGO/note.md",
                            List.of(CV))))
                    .willReturn(new Registration(BRISAGO, false));

            assertThat(post("""
                    {"company": " BRISAGO ", "role": "Senior Software Engineer", "link": " ", "appliedAt": "2026-11-10",
                     "channel": "LinkedIn", "salary": "140000 CHF", "notePath": "/Users/me/applys/BRISAGO/note.md",
                     "files": [{"kind": "cv", "path": " /Users/me/applys/BRISAGO/cv.pdf "}]}""")).hasStatus(HttpStatus.CREATED).bodyJson().isLenientlyEqualTo("""
                            {"id": "a1", "version": 3}""");
        }

        @Test
        void register_sameStored_returnsOkWithStored() {
            given(applications.register(new ApplicationRegistration(
                            "BRISAGO", "Senior Software Engineer", null, SENT, null, null, null, List.of())))
                    .willReturn(new Registration(BRISAGO, true));

            assertThat(post("""
                    {"company": "BRISAGO", "role": "Senior Software Engineer", "appliedAt": "2026-11-10"}""")).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
                            {"id": "a1", "notePath": "/Users/me/applys/BRISAGO/note.md"}""");
        }

        @Test
        void register_dayAfterToday_returnsBadRequest() {
            given(applications.register(new ApplicationRegistration(
                            "BRISAGO", "Engineer", null, TODAY.plusDays(1), null, null, null, List.of())))
                    .willThrow(refusalOf(() -> Application.requireSentBy(TODAY.plusDays(1), TODAY)));

            ProblemAssert.assertThat(post("""
                    {"company": "BRISAGO", "role": "Engineer", "appliedAt": "2026-12-02"}"""))
                    .isProblem(HttpStatus.BAD_REQUEST, "appliedAt cannot be after today (2026-12-01)");
        }

        @Test
        void register_noRole_returnsBadRequest() {
            ProblemAssert.assertThat(post("{\"company\": \"BRISAGO\"}"))
                    .isProblem(HttpStatus.BAD_REQUEST, "role is required");
            verifyNoInteractions(applications);
        }

        @Test
        void register_blankCompany_returnsBadRequest() {
            ProblemAssert.assertThat(post("{\"company\": \" \", \"role\": \"Engineer\"}"))
                    .isProblem(HttpStatus.BAD_REQUEST, "Invalid application: company and role must not be blank");
        }

        @Test
        void register_fileOfUnknownKind_returnsBadRequest() {
            ProblemAssert.assertThat(post("""
                    {"company": "BRISAGO", "role": "Engineer", "files": [{"kind": "pdf", "path": "/cv.pdf"}]}""")).isProblem(HttpStatus.BAD_REQUEST, "Unknown kind 'pdf'");
            verifyNoInteractions(applications);
        }
    }

    @Nested
    class Update {

        @Test
        void update_companyRenamed_answersWithTheCompanyRecordsName() {
            given(applications.update("a1", INTERVIEW_TODAY, 3L)).willReturn(in(ApplicationStatus.OFFER));
            given(companies.namesOf(Set.of("c1"))).willReturn(Map.of("c1", "Gelbe Post AG"));

            assertThat(patch("""
                    {"version": 3, "event": {"status": "interview"}}""")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                            {"id": "a1", "company": "Gelbe Post AG", "companyId": "c1"}""");
        }

        @Test
        void update_eventAndFields_returnsChangedApplication() {
            ApplicationUpdate update = new ApplicationUpdate(
                    new TimelineEntry(INTERVIEWED, ApplicationStatus.INTERVIEW, "First interview"),
                    SENT,
                    "LinkedIn",
                    "140000 CHF",
                    "/Users/me/applys/BRISAGO/BRISAGO.md",
                    List.of(CV));
            given(applications.update("a1", update, 3L)).willReturn(in(ApplicationStatus.INTERVIEW));

            assertThat(patch("""
                    {"version": 3,
                     "event": {"at": "2026-11-20", "status": "interview", "note": "First interview"},
                     "appliedAt": "2026-11-10", "channel": "LinkedIn", "salary": "140000 CHF",
                     "notePath": "/Users/me/applys/BRISAGO/BRISAGO.md",
                     "files": [{"kind": "cv", "path": "/Users/me/applys/BRISAGO/cv.pdf"}]}""")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                            {"id": "a1", "status": "interview",
                             "events": [{"at": "2026-11-20", "status": "interview", "note": null}],
                             "version": 3}""");
        }

        @Test
        void update_emptyChannelAndAbsentFields_erasesChannelAndKeepsTheRest() {
            given(applications.update("a1", new ApplicationUpdate(null, null, "", null, null, List.of()), 3L))
                    .willReturn(BRISAGO);

            assertThat(patch("""
                    {"version": 3, "channel": "", "salary": null}""")).hasStatusOk();
        }

        @Test
        void update_eventWithoutDayOrNote_sendsTodayAsNull() {
            given(applications.update("a1", INTERVIEW_TODAY, 3L)).willReturn(in(ApplicationStatus.INTERVIEW));

            assertThat(patch("""
                    {"version": 3, "event": {"status": "interview"}}""")).hasStatusOk();
        }

        @Test
        void update_noVersion_returnsBadRequest() {
            ProblemAssert.assertThat(patch("""
                    {"channel": "LinkedIn"}""")).isProblem(HttpStatus.BAD_REQUEST, "version is required");
            verifyNoInteractions(applications);
        }

        @ParameterizedTest
        @MethodSource("refusedBodies")
        void update_bodyRefusedBeforeTheService_returnsBadRequest(String body, String detail) {
            ProblemAssert.assertThat(patch(body)).isProblem(HttpStatus.BAD_REQUEST, detail);
            verifyNoInteractions(applications);
        }

        static Stream<Arguments> refusedBodies() {
            return Stream.of(
                    Arguments.of(
                            "{\"version\": 3}",
                            "Nothing to change: send an event, appliedAt, channel, salary, notePath or files"),
                    Arguments.of(
                            "{\"version\": 3, \"files\": []}",
                            "Nothing to change: send an event, appliedAt, channel, salary, notePath or files"),
                    Arguments.of(
                            "{\"version\": 3, \"event\": {\"status\": \"applied\"}}",
                            "Applied is where an application starts; an event takes: Interview, Offer, Rejected, "
                                    + "Withdrawn, No answer"),
                    Arguments.of(
                            "{\"version\": 3, \"event\": {\"status\": \"hired\"}}",
                            "Unknown status 'hired', use one of: interview, offer, rejected, withdrawn, "
                                    + "no_response"),
                    Arguments.of(
                            "{\"version\": 3, \"files\": [{\"kind\": \"pdf\", \"path\": \"/cv.pdf\"}]}",
                            "Unknown kind 'pdf'"),
                    Arguments.of("{\"version\": 3, \"files\": [{\"path\": \"/cv.pdf\"}]}", "kind is required"),
                    Arguments.of(
                            "{\"version\": 3, \"files\": [{\"kind\": \"cv\", \"path\": \" \"}]}",
                            "path must not be blank"),
                    Arguments.of("{\"version\": 3, \"files\": [null]}", "file is required"));
        }

        @ParameterizedTest
        @MethodSource("refusals")
        void update_refusedByTheApplication_returnsItsText(Throwable refusal, HttpStatus status, String detail) {
            given(applications.update("a1", INTERVIEW_TODAY, 3L)).willThrow(refusal);

            ProblemAssert.assertThat(patch("""
                    {"version": 3, "event": {"status": "interview"}}""")).isProblem(status, detail);
        }

        static Stream<Arguments> refusals() {
            return Stream.of(
                    Arguments.of(
                            refusalOf(() -> BRISAGO.withEvent(TODAY, null, " ", TODAY)),
                            HttpStatus.BAD_REQUEST,
                            "An event needs a status or a note"),
                    Arguments.of(
                            refusalOf(() ->
                                    BRISAGO.withEvent(SENT.minusDays(1), ApplicationStatus.INTERVIEW, null, TODAY)),
                            HttpStatus.BAD_REQUEST,
                            "An event cannot be dated before the application was sent (2026-11-10)"),
                    Arguments.of(
                            refusalOf(() ->
                                    BRISAGO.withEvent(TODAY.plusDays(1), ApplicationStatus.INTERVIEW, null, TODAY)),
                            HttpStatus.BAD_REQUEST,
                            "An event cannot be dated after today (2026-12-01)"),
                    Arguments.of(
                            refusalOf(() -> in(ApplicationStatus.INTERVIEW)
                                    .withEvent(INTERVIEWED.minusDays(1), ApplicationStatus.OFFER, null, TODAY)),
                            HttpStatus.BAD_REQUEST,
                            "A change of status cannot be dated before the last one (2026-11-20)"),
                    Arguments.of(
                            refusalOf(() -> BRISAGO.withAppliedAt(TODAY.plusDays(1), TODAY)),
                            HttpStatus.BAD_REQUEST,
                            "appliedAt cannot be after today (2026-12-01)"),
                    Arguments.of(
                            refusalOf(() -> in(ApplicationStatus.INTERVIEW).withAppliedAt(TODAY, TODAY)),
                            HttpStatus.BAD_REQUEST,
                            "appliedAt cannot be after the first event (2026-11-20)"),
                    Arguments.of(
                            refusalOf(() -> BRISAGO.withEvent(TODAY, null, "n".repeat(501), TODAY)),
                            HttpStatus.BAD_REQUEST,
                            "note is longer than 500 characters"),
                    Arguments.of(
                            refusalOf(() -> BRISAGO.withChannel("c".repeat(101))),
                            HttpStatus.BAD_REQUEST,
                            "channel is longer than 100 characters"),
                    Arguments.of(
                            refusalOf(() -> BRISAGO.withSalary("s".repeat(101))),
                            HttpStatus.BAD_REQUEST,
                            "salary is longer than 100 characters"),
                    Arguments.of(
                            refusalOf(() -> withFullTimeline().withEvent(TODAY, null, "One more", TODAY)),
                            HttpStatus.BAD_REQUEST,
                            "An application keeps at most 200 events"),
                    Arguments.of(
                            refusalOf(() -> BRISAGO.withPaths(" ", List.of())),
                            HttpStatus.BAD_REQUEST,
                            "notePath must not be blank"),
                    Arguments.of(
                            refusalOf(() -> in(ApplicationStatus.OFFER)
                                    .withEvent(TODAY, ApplicationStatus.INTERVIEW, null, TODAY)),
                            HttpStatus.CONFLICT,
                            "The application has the status Offer and cannot change to Interview."),
                    Arguments.of(
                            refusalOf(() -> in(ApplicationStatus.REJECTED)
                                    .withEvent(TODAY, ApplicationStatus.INTERVIEW, null, TODAY)),
                            HttpStatus.CONFLICT,
                            "The application is Rejected: its status no longer changes, record a note instead."),
                    Arguments.of(
                            new ConcurrentUpdateException(StoreRefusal.APPLICATION_CHANGED.with()),
                            HttpStatus.CONFLICT,
                            "This application changed since it was read, or is gone."),
                    Arguments.of(
                            DuplicateApplicationException.of(BRISAGO),
                            HttpStatus.CONFLICT,
                            "Another application to BRISAGO as Senior Software Engineer sent on 2026-11-10 is "
                                    + "already stored"),
                    Arguments.of(
                            new UnknownApplicationException("a1"), HttpStatus.NOT_FOUND, "Unknown application 'a1'"),
                    Arguments.of(
                            new UnknownVacancyException("vacancy-1"), HttpStatus.NOT_FOUND, "No vacancy vacancy-1"));
        }
    }
}
