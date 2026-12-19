package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeLogoDownloader;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyLogo;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import java.util.List;
import org.junit.jupiter.api.Test;

class CollectServiceLogosTest extends CollectHarness {

    private static final String LOGO = "https://media.jobs.ch/images/logo-1";
    private static final String OTHER_LOGO = "https://media.jobs.ch/images/logo-2";

    private static VacancyCardFixture cardShowing(String externalId, String company, String logo) {
        return VacancyCardFixture.create()
                .withExternalId(externalId)
                .withCompany(company)
                .withLogoUrl(logo);
    }

    private void cardWithLogo() {
        jobsch.withPages(
                        "java",
                        List.of(VacancyCardFixture.create()
                                .withExternalId("a1")
                                .withLogoUrl(LOGO)
                                .build()))
                .withText("a1", "Java and Spring.");
    }

    @Test
    void start_cardWithLogo_downloadsItForTheNewCompany() {
        cardWithLogo();
        logoDownloader.withPicture(LOGO);

        service().start(CollectCommand.ALL);

        assertThat(companies.findAll())
                .singleElement()
                .satisfies(company -> assertThat(logos.find(company.id())).contains(FakeLogoDownloader.PICTURE))
                .extracting(Company::logo)
                .isInstanceOf(CompanyLogo.Stored.class);
    }

    @Test
    void start_dryRun_downloadsNoLogo() {
        cardWithLogo();

        service().start(new CollectCommand(null, true));

        assertThat(logoDownloader.asked()).isEmpty();
    }

    @Test
    void start_cardDroppedByItsTitle_asksForNoLogo() {
        jobsch.withPages(
                "java",
                List.of(cardShowing("a1", "Example AG", LOGO)
                        .withRole("Junior Engineer")
                        .build()));

        service().start(CollectCommand.ALL);

        assertThat(logoDownloader.asked()).isEmpty();
    }

    @Test
    void start_cardOfABlockedCompany_asksForNoLogo() {
        companies.insert(CompanyFixture.create()
                .unsaved()
                .withName("Example AG")
                .withBlocked("Consulting")
                .build());
        jobsch.withPages("java", List.of(cardShowing("a1", "Example AG", LOGO).build()));

        service().start(CollectCommand.ALL);

        assertThat(logoDownloader.asked()).isEmpty();
    }

    @Test
    void start_textTakenByALaterCollection_downloadsTheLogoAfterIt() {
        sourceConfigs.replace(
                SourceConfigFixture.create().withId("jobsch").withTextsPerRun(1).build());
        jobsch.withPages(
                        "java",
                        List.of(
                                cardShowing("a1", "Example AG", LOGO).build(),
                                cardShowing("a2", "Sample GmbH", OTHER_LOGO).build()))
                .withText("a1", "Java and Spring.")
                .withText("a2", "Kotlin and Java.");
        logoDownloader.withPicture(LOGO).withPicture(OTHER_LOGO);
        service().start(CollectCommand.ALL);
        List<String> askedByTheFirstCollection = List.copyOf(logoDownloader.asked());

        serviceAt(LATER).start(CollectCommand.ALL);

        assertThat(askedByTheFirstCollection).containsExactly(LOGO);
        assertThat(logoDownloader.asked()).containsExactly(LOGO, OTHER_LOGO);
    }

    @Test
    void start_logoRefused_endsTheRunOk() {
        cardWithLogo();

        List<String> runIds = service().start(CollectCommand.ALL);

        RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk();
    }
}
