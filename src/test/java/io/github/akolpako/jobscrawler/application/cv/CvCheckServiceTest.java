package io.github.akolpako.jobscrawler.application.cv;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeCvFitRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCvRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFit;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.cv.CvChecks;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.CvKeyword;
import io.github.akolpako.jobscrawler.domain.cv.CvSection;
import io.github.akolpako.jobscrawler.domain.cv.KeywordSource;
import io.github.akolpako.jobscrawler.domain.cv.SectionDictionary;
import io.github.akolpako.jobscrawler.domain.cv.advice.KeywordImportance;
import io.github.akolpako.jobscrawler.domain.fixture.CvExtractFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFitAdviceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitKeywordFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class CvCheckServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T09:00:00Z");
    private static final SectionDictionary SECTIONS = new SectionDictionary(Arrays.stream(CvSection.values())
            .collect(Collectors.toMap(Function.identity(), section -> List.of(section.name()))));

    private final FakeCvRepository records = new FakeCvRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeCvFitRepository fits = new FakeCvFitRepository();
    private final CvCheckService service = new CvCheckService(new CvChecks(SECTIONS), records, vacancies, fits);

    @Test
    void fit_withCv_checksVacancyInLanguageOfItsTranslation() {
        records.save(CvFixture.create()
                .withExtract(CvExtractFixture.create()
                        .withText("Alex Example\nSenior Software Engineer\nJava, Spring")
                        .build())
                .build());
        Vacancy vacancy = store(
                vacancies,
                VacancyFixture.create()
                        .withText("We build payment systems in Java and AWS.")
                        .withTranslation(new Translation("de", MainLanguage.EN, "Text", NOW))
                        .fetched());

        CvFit fit = service.fit(vacancy.id());

        assertThat(fit.cv()).isTrue();
        assertThat(fit.text()).isTrue();
        assertThat(fit.findings())
                .containsExactly(
                        new CvFinding.Keywords(KeywordSource.SHAPE, List.of(new CvKeyword("AWS", null, false))),
                        new CvFinding.LanguageMatch("de", "en"),
                        new CvFinding.Headline(true, "Senior Software Engineer"));
    }

    @Test
    void fit_storedAdviceOnThisCv_givesWordsOfModelFoundAlsoByOtherSpelling() {
        Vacancy vacancy = storedVacancyAndCv("Senior Software Engineer\nKubernetes, Java");
        fits.save(CvFitAdviceFixture.create()
                .withVacancyId(vacancy.id())
                .withKeywords(
                        FitKeywordFixture.create().withTerm("K8s", "Kubernetes").build(),
                        FitKeywordFixture.create()
                                .withTerm("Kotlin")
                                .preferred()
                                .build(),
                        FitKeywordFixture.create().withTerm("Java").build())
                .build());

        CvFit fit = service.fit(vacancy.id());

        assertThat(fit.findings().getFirst())
                .isEqualTo(new CvFinding.Keywords(
                        KeywordSource.MODEL,
                        List.of(
                                new CvKeyword("K8s", KeywordImportance.REQUIRED, true),
                                new CvKeyword("Kotlin", KeywordImportance.PREFERRED, false),
                                new CvKeyword("Java", KeywordImportance.REQUIRED, true))));
    }

    @Test
    void fit_storedAdviceOnReplacedCv_givesWordsByShape() {
        Vacancy vacancy = storedVacancyAndCv("Senior Software Engineer\nKotlin");
        fits.save(CvFitAdviceFixture.create()
                .withVacancyId(vacancy.id())
                .withCvId("cv-0")
                .build());

        CvFit fit = service.fit(vacancy.id());

        assertThat(fit.findings().getFirst())
                .isEqualTo(new CvFinding.Keywords(KeywordSource.SHAPE, List.of(new CvKeyword("AWS", null, false))));
    }

    private Vacancy storedVacancyAndCv(String cvText) {
        records.save(CvFixture.create()
                .withExtract(CvExtractFixture.create().withText(cvText).build())
                .build());
        return store(
                vacancies,
                VacancyFixture.create().withText("We use Kotlin on AWS.").fetched());
    }

    @Test
    void fit_cvWithoutText_saysSoAndHasNoFindings() {
        records.save(CvFixture.create()
                .withExtract(CvExtractFixture.create()
                        .withText("Alex Example")
                        .withPictures(1)
                        .build())
                .build());
        Vacancy vacancy =
                store(vacancies, VacancyFixture.create().withText("We use AWS.").fetched());

        assertThat(service.fit(vacancy.id())).isEqualTo(new CvFit(true, false, List.of()));
    }

    @Test
    void fit_withoutCv_hasNoFindings() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().fetched());

        assertThat(service.fit(vacancy.id())).isEqualTo(new CvFit(false, false, List.of()));
    }

    @Test
    void fit_unknownVacancy_isRefused() {
        assertThatThrownBy(() -> service.fit("vacancy-9")).isInstanceOf(UnknownVacancyException.class);
    }

    @Test
    void findings_storedCv_areGeneralChecks() {
        List<CvFinding> findings = service.findings(CvFixture.create().build());

        assertThat(findings).hasSize(12);
    }
}
