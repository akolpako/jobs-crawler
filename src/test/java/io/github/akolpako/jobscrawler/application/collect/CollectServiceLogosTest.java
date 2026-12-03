package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeLogoDownloader;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyLogo;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import java.util.List;
import org.junit.jupiter.api.Test;

class CollectServiceLogosTest extends CollectHarness {

    private static final String LOGO = "https://media.jobs.ch/images/logo-1";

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
    void start_logoRefused_endsTheRunOk() {
        cardWithLogo();

        List<String> runIds = service().start(CollectCommand.ALL);

        RunsAssert.assertThat(runsOf(runIds)).singleElement().isOk();
    }
}
