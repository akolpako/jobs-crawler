package io.github.akolpako.jobscrawler.application.port.out.tracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.Note;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent.StatusChange;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

public abstract class ApplicationRepositoryContract {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    private static final String LINKEDIN_POSTING = "https://www.linkedin.com/jobs/view/4000000102/";

    protected abstract ApplicationRepository repository();

    private static ApplicationFixture registeredOutsidePipeline() {
        return ApplicationFixture.create().withoutVacancyId().withoutCompanyId().withLink(LINKEDIN_POSTING);
    }

    private static Application withTimeline() {
        return ApplicationFixture.create()
                .withChannel("LinkedIn")
                .withSalary("140000 CHF")
                .withEvents(
                        new Note(LocalDate.of(2026, 11, 12), "Coding challenge link received"),
                        new StatusChange(LocalDate.of(2026, 11, 18), ApplicationStatus.INTERVIEW, "First interview"),
                        new StatusChange(LocalDate.of(2026, 11, 25), ApplicationStatus.REJECTED, null))
                .build();
    }

    @Test
    void insert_newApplication_assignsId() {
        Application stored = repository().insert(ApplicationFixture.create().build());

        assertThat(stored.id()).isNotBlank();
    }

    @Test
    void insert_newApplication_isListedUnchanged() {
        Application application = ApplicationFixture.create().build();

        repository().insert(application);

        assertThat(repository().findAll())
                .singleElement()
                .usingRecursiveComparison()
                .ignoringFields("id", "version")
                .isEqualTo(application);
    }

    @Test
    void insert_withNoteAndFiles_isListedUnchanged() {
        Application application = ApplicationFixture.create()
                .withNote(
                        "/notes/Example.md",
                        new FileRef(FileRef.Kind.CV, "/notes/cv.pdf"),
                        new FileRef(FileRef.Kind.OTHER, "/notes/x"))
                .build();

        Application stored = repository().insert(application);

        assertThat(repository().findAll()).containsExactly(stored);
        assertThat(stored)
                .usingRecursiveComparison()
                .ignoringFields("id", "version")
                .isEqualTo(application);
    }

    @Test
    void insert_outsidePipeline_isListedUnchanged() {
        Application stored = repository()
                .insert(ApplicationFixture.create().outsidePipeline().build());

        assertThat(repository().findAll()).containsExactly(stored);
    }

    @Test
    void insert_applicationWithId_isRejected() {
        Application stored = repository().insert(ApplicationFixture.create().build());

        assertThatThrownBy(() -> repository().insert(stored)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void findAll_severalStored_newestFirst() {
        repository().insert(appliedAt("Older", LocalDate.of(2026, 9, 1)));
        repository().insert(appliedAt("Newest", LocalDate.of(2026, 11, 1)));
        repository().insert(appliedAt("Middle", LocalDate.of(2026, 10, 1)));

        assertThat(repository().findAll()).extracting(Application::role).containsExactly("Newest", "Middle", "Older");
    }

    private static Application appliedAt(String role, LocalDate appliedAt) {
        return ApplicationFixture.create()
                .withRole(role)
                .withoutVacancyId()
                .withoutLink()
                .withAppliedAt(appliedAt)
                .build();
    }

    @Test
    void insert_secondApplicationToSameVacancy_isRejected() {
        repository().insert(ApplicationFixture.create().withVacancyId("v1").build());

        assertThatThrownBy(() -> repository()
                        .insert(ApplicationFixture.create().withVacancyId("v1").build()))
                .isInstanceOf(DuplicateApplicationException.class);
    }

    @Test
    void insert_severalOutsidePipelineOfOtherRoles_areAllStored() {
        repository().insert(ApplicationFixture.create().outsidePipeline().build());
        repository()
                .insert(ApplicationFixture.create()
                        .outsidePipeline()
                        .withRole("Architect")
                        .build());

        assertThat(repository().findAll()).hasSize(2);
    }

    @Test
    void findByVacancyId_stored_returnsIt() {
        Application stored = repository()
                .insert(ApplicationFixture.create().withVacancyId("v1").build());
        repository().insert(ApplicationFixture.create().withVacancyId("v2").build());

        assertThat(repository().findByVacancyId("v1")).contains(stored);
    }

    @Test
    void findByVacancyId_none_isEmpty() {
        assertThat(repository().findByVacancyId("v1")).isEmpty();
    }

    @Test
    void findByCompanyId_otherCompanies_returnsOnlyItsOwn() {
        Application own = repository()
                .insert(ApplicationFixture.create().withCompanyId("company-1").build());
        repository()
                .insert(ApplicationFixture.create()
                        .withCompanyId("company-2")
                        .withVacancyId("vacancy-2")
                        .build());
        repository().insert(ApplicationFixture.create().outsidePipeline().build());

        assertThat(repository().findByCompanyId("company-1")).containsExactly(own);
    }

    @Test
    void findByCompanyId_noApplications_isEmpty() {
        assertThat(repository().findByCompanyId("company-1")).isEmpty();
    }

    @Test
    void moveToCompany_applicationsOfCompany_areLinkedToOther() {
        repository().insert(ApplicationFixture.create().withCompanyId("c1").build());
        repository()
                .insert(ApplicationFixture.create()
                        .withCompanyId("c1")
                        .withRole("Second")
                        .withVacancyId("vacancy-2")
                        .build());
        repository()
                .insert(ApplicationFixture.create()
                        .withCompanyId("c3")
                        .withVacancyId("vacancy-3")
                        .build());

        int moved = repository().moveToCompany("c1", "c2");

        assertThat(moved).isEqualTo(2);
        assertThat(repository().findByCompanyId("c2")).hasSize(2);
        assertThat(repository().findByCompanyId("c1")).isEmpty();
        assertThat(repository().findByCompanyId("c3")).hasSize(1);
    }

    @Test
    void insert_newApplication_hasFirstVersion() {
        Application stored = repository().insert(ApplicationFixture.create().build());

        assertThat(stored.version()).isZero();
    }

    @Test
    void insert_applicationWithVersion_isRejected() {
        Application versioned = ApplicationFixture.create().withVersion(0).build();

        assertThatThrownBy(() -> repository().insert(versioned)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void insert_withChannelSalaryAndTimeline_isReadBackUnchanged() {
        Application application = withTimeline();

        Application stored = repository().insert(application);

        assertThat(repository().findById(stored.id()))
                .get()
                .usingRecursiveComparison()
                .ignoringFields("id", "version")
                .isEqualTo(application);
    }

    @Test
    void findById_stored_returnsIt() {
        Application stored = repository().insert(withTimeline());

        assertThat(repository().findById(stored.id())).contains(stored);
    }

    @Test
    void findById_none_isEmpty() {
        assertThat(repository().findById("a-missing")).isEmpty();
    }

    @Test
    void update_changedApplication_isReadBackWithNextVersion() {
        Application stored = repository().insert(registeredOutsidePipeline().build());
        Application changed = stored.withChannel("LinkedIn")
                .withEvent(LocalDate.of(2026, 11, 18), ApplicationStatus.INTERVIEW, "First interview", TODAY);

        Application updated = repository().update(changed);

        assertThat(updated.version()).isEqualTo(1L);
        assertThat(repository().findById(stored.id())).contains(updated);
        assertThat(updated).usingRecursiveComparison().ignoringFields("version").isEqualTo(changed);
    }

    @Test
    void update_staleCopy_throwsConcurrentUpdate() {
        Application stored = repository().insert(ApplicationFixture.create().build());
        repository().update(stored.withChannel("LinkedIn"));

        assertThatThrownBy(() -> repository().update(stored.withSalary("140000 CHF")))
                .isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_goneApplication_throwsConcurrentUpdate() {
        Application gone =
                ApplicationFixture.create().withId("a-gone").withVersion(0).build();

        assertThatThrownBy(() -> repository().update(gone)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_withoutVersion_isRejected() {
        Application unversioned = ApplicationFixture.create().withId("a-1").build();

        assertThatThrownBy(() -> repository().update(unversioned)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void update_withoutId_isRejected() {
        Application unsaved = ApplicationFixture.create().withVersion(0).build();

        assertThatThrownBy(() -> repository().update(unsaved)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void insert_sameLinkOutsidePipeline_throwsDuplicate() {
        repository().insert(registeredOutsidePipeline().build());
        Application sameLink = registeredOutsidePipeline()
                .withRole("Architect")
                .withLink("HTTPS://www.LinkedIn.com/jobs/view/4000000102")
                .withAppliedAt(LocalDate.of(2026, 11, 11))
                .build();

        assertThatThrownBy(() -> repository().insert(sameLink))
                .isInstanceOf(DuplicateApplicationException.class)
                .hasMessage("Another application to Example Post AG as Architect sent on 2026-11-11 is already "
                        + "stored");
    }

    @Test
    void insert_sameCompanyRoleAndDayOutsidePipeline_throwsDuplicate() {
        repository().insert(registeredOutsidePipeline().build());
        Application sameRole = registeredOutsidePipeline()
                .withCompany("EXAMPLE POST AG")
                .withLink("https://example.org/careers/1")
                .build();

        assertThatThrownBy(() -> repository().insert(sameRole)).isInstanceOf(DuplicateApplicationException.class);
    }

    @Test
    void insert_outsidePipelineLikeApplicationOfPipeline_isStored() {
        repository()
                .insert(ApplicationFixture.create().withLink(LINKEDIN_POSTING).build());

        repository().insert(registeredOutsidePipeline().build());

        assertThat(repository().findAll()).hasSize(2);
    }

    @Test
    void insert_twoApplicationsOfPipelineWithSameCompanyRoleAndDay_areBothStored() {
        repository().insert(ApplicationFixture.create().build());

        repository()
                .insert(ApplicationFixture.create().withVacancyId("vacancy-2").build());

        assertThat(repository().findAll()).hasSize(2);
    }

    @Test
    void update_appliedAtOfOtherRegistration_throwsDuplicate() {
        repository().insert(registeredOutsidePipeline().withoutLink().build());
        Application later = repository()
                .insert(registeredOutsidePipeline()
                        .withoutLink()
                        .withAppliedAt(LocalDate.of(2026, 11, 12))
                        .build());

        assertThatThrownBy(() -> repository().update(later.withAppliedAt(LocalDate.of(2026, 11, 10), TODAY)))
                .isInstanceOf(DuplicateApplicationException.class);
    }

    @Test
    void update_appliedAtToFreeDay_movesItsKeys() {
        Application stored = repository().insert(registeredOutsidePipeline().build());
        repository().update(stored.withAppliedAt(LocalDate.of(2026, 11, 9), TODAY));

        Application onOldDay = repository()
                .insert(registeredOutsidePipeline()
                        .withLink("https://example.org/careers/1")
                        .build());

        assertThat(repository().findAll()).contains(onOldDay).hasSize(2);
    }

    @Test
    void moveToCompany_movedApplication_getsNextVersion() {
        Application stored = repository()
                .insert(ApplicationFixture.create().withCompanyId("c1").build());

        repository().moveToCompany("c1", "c2");

        assertThat(repository().findById(stored.id()))
                .get()
                .extracting(Application::companyId, Application::version)
                .containsExactly("c2", 1L);
    }
}
