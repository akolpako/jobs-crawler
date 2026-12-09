package io.github.akolpako.jobscrawler.domain.cv;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.cv.advice.KeywordImportance;
import io.github.akolpako.jobscrawler.domain.fixture.CvExtractFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitKeywordFixture;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CvChecksTest {

    private static final SectionDictionary SECTIONS = new SectionDictionary(Map.of(
            CvSection.EXPERIENCE, List.of("Experience", "Berufserfahrung"),
            CvSection.EDUCATION, List.of("Education", "Ausbildung"),
            CvSection.SKILLS, List.of("Skills", "Compétences techniques"),
            CvSection.SUMMARY, List.of("Profile"),
            CvSection.LANGUAGES, List.of("Languages"),
            CvSection.CERTIFICATIONS, List.of("Certifications")));

    private static final CvExtract SCAN =
            CvExtractFixture.create().withText("Alex Example").withPictures(1).build();
    private static final String READABLE = "Alex Example, Java engineer. ".repeat(10);
    private static final String CV_TEXT = """
            Alex Example
            Senior Java Engineer
            alex@example.com
            Profile
            I build services in Java, Spring Boot and PostgreSQL on AWS.
            Experience
            03/2021 – present Example Systems AG
            06/2017 – 02/2021 Sample Data GmbH
            Education
            2012 – 2017 Made-up University
            Skills
            Java, Node.js, Kubernetes
            """;

    private final CvChecks checks = new CvChecks(SECTIONS);

    private <T extends CvFinding> T general(CvExtractFixture extract, Class<T> type) {
        return general(CvFixture.create().withExtract(extract.build()), type);
    }

    private <T extends CvFinding> T general(CvFixture cv, Class<T> type) {
        return checks.general(cv.build()).stream()
                .filter(type::isInstance)
                .map(type::cast)
                .findFirst()
                .orElseThrow();
    }

    private <T extends CvFinding> T forVacancy(String cvText, CvVacancy vacancy, Class<T> type) {
        return checks.forVacancy(CvExtractFixture.create().withText(cvText).build(), vacancy).stream()
                .filter(type::isInstance)
                .map(type::cast)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void general_anyCv_givesEveryGeneralCheckInOrder() {
        List<CvFinding> findings = checks.general(CvFixture.create().build());

        assertThat(findings)
                .extracting(CvFinding::key)
                .containsExactly(
                        CvFindingKey.EXTRACTION,
                        CvFindingKey.COPY_PROTECTION,
                        CvFindingKey.CONTACTS,
                        CvFindingKey.SECTIONS,
                        CvFindingKey.DATES,
                        CvFindingKey.LENGTH,
                        CvFindingKey.FONTS,
                        CvFindingKey.PICTURES,
                        CvFindingKey.LAYOUT,
                        CvFindingKey.CHARACTERS,
                        CvFindingKey.FILE_SIZE,
                        CvFindingKey.LANGUAGE);
    }

    @Test
    void general_docx_leavesOutChecksOfPdf() {
        List<CvFinding> findings = checks.general(CvFixture.create().asDocx().build());

        assertThat(findings)
                .extracting(CvFinding::key)
                .doesNotContain(CvFindingKey.COPY_PROTECTION, CvFindingKey.FONTS)
                .contains(CvFindingKey.LENGTH, CvFindingKey.LAYOUT);
    }

    @Test
    void general_scan_givesOnlyChecksThatDoNotReadText() {
        List<CvFinding> findings = checks.general(CvFixture.create()
                .withExtract(CvExtractFixture.create()
                        .withText("Alex Example")
                        .withPictures(1)
                        .build())
                .build());

        assertThat(findings)
                .extracting(CvFinding::key)
                .containsExactly(
                        CvFindingKey.EXTRACTION,
                        CvFindingKey.COPY_PROTECTION,
                        CvFindingKey.PICTURES,
                        CvFindingKey.FILE_SIZE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"(m/w/d)", "80-100%", " (w/m/d) 100 % "})
    void forVacancy_roleOfOnlyMarks_givesNoHeadline(String role) {
        List<CvFinding> findings =
                checks.forVacancy(CvExtractFixture.create().build(), new CvVacancy(role, "We use AWS.", null));

        assertThat(findings)
                .extracting(CvFinding::key)
                .containsExactly(CvFindingKey.KEYWORDS, CvFindingKey.LANGUAGE_MATCH);
    }

    @Test
    void forVacancy_wordsOfModel_areFoundByTermOrOtherSpelling() {
        CvFinding.Keywords finding = (CvFinding.Keywords) checks.forVacancy(
                        CvExtractFixture.create().withText(CV_TEXT).build(),
                        new CvVacancy("Java Engineer", "We use AWS.", null),
                        List.of(
                                FitKeywordFixture.create().withTerm("NodeJS").build(),
                                FitKeywordFixture.create()
                                        .withTerm("K8s", "Kubernetes")
                                        .preferred()
                                        .build(),
                                FitKeywordFixture.create()
                                        .withTerm("Kotlin", "KMP")
                                        .build()))
                .getFirst();

        assertThat(finding)
                .isEqualTo(new CvFinding.Keywords(
                        KeywordSource.MODEL,
                        List.of(
                                new CvKeyword("NodeJS", KeywordImportance.REQUIRED, true),
                                new CvKeyword("K8s", KeywordImportance.PREFERRED, true),
                                new CvKeyword("Kotlin", KeywordImportance.REQUIRED, false))));
    }

    @Test
    void forVacancy_scan_givesNoChecks() {
        List<CvFinding> findings = checks.forVacancy(SCAN, new CvVacancy("Java Engineer", "We use AWS.", null));

        assertThat(findings).isEmpty();
    }

    @Test
    void forVacancy_scanWithWordsOfModel_givesNoChecks() {
        List<CvFinding> findings = checks.forVacancy(
                SCAN,
                new CvVacancy("Java Engineer", "We use AWS.", null),
                List.of(FitKeywordFixture.create().withTerm("AWS").build()));

        assertThat(findings).isEmpty();
    }

    @Test
    void forVacancy_anyVacancy_givesKeywordsLanguageAndHeadline() {
        List<CvFinding> findings = checks.forVacancy(
                CvExtractFixture.create().build(), new CvVacancy("Java Engineer", "We use AWS.", null));

        assertThat(findings)
                .extracting(CvFinding::key)
                .containsExactly(CvFindingKey.KEYWORDS, CvFindingKey.LANGUAGE_MATCH, CvFindingKey.HEADLINE);
    }

    @Nested
    class Extraction {

        @Test
        void readableText_isFullAndOk() {
            CvFinding.Extraction finding =
                    general(CvExtractFixture.create().withText(READABLE), CvFinding.Extraction.class);

            assertThat(finding).isEqualTo(new CvFinding.Extraction(ExtractionLevel.FULL, 250, List.of(), 0));
            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }

        @Test
        void pageWithoutText_isPartialAndWarns() {
            CvFinding.Extraction finding = general(
                    CvExtractFixture.create().withText(READABLE).withPages(2, List.of(2)), CvFinding.Extraction.class);

            assertThat(finding.level()).isEqualTo(ExtractionLevel.PARTIAL);
            assertThat(finding.severity()).isEqualTo(CvSeverity.WARN);
        }

        @ParameterizedTest
        @CsvSource({"2, FULL", "3, PARTIAL"})
        void unmapped_pastOnePercent_isPartial(int unmapped, ExtractionLevel level) {
            CvFinding.Extraction finding = general(
                    CvExtractFixture.create().withText(READABLE).withUnmapped(unmapped), CvFinding.Extraction.class);

            assertThat(finding.level()).isEqualTo(level);
        }

        @Test
        void fewCharactersWithPicture_isScanAndFails() {
            CvFinding.Extraction finding = general(
                    CvExtractFixture.create().withText("Alex Example").withPictures(1), CvFinding.Extraction.class);

            assertThat(finding.level()).isEqualTo(ExtractionLevel.NONE);
            assertThat(finding.severity()).isEqualTo(CvSeverity.FAIL);
        }

        @Test
        void fewCharactersWithoutPicture_isFull() {
            CvFinding.Extraction finding =
                    general(CvExtractFixture.create().withText("Alex Example"), CvFinding.Extraction.class);

            assertThat(finding.level()).isEqualTo(ExtractionLevel.FULL);
        }

        @Test
        void hasText_scan_isFalse() {
            assertThat(CvChecks.hasText(CvExtractFixture.create()
                            .withText(" ")
                            .withPictures(1)
                            .build()))
                    .isFalse();
        }
    }

    @Nested
    class CopyProtection {

        @Test
        void forbidden_warns() {
            CvFinding.CopyProtection finding =
                    general(CvExtractFixture.create().copyProtected(), CvFinding.CopyProtection.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.WARN);
        }

        @Test
        void allowed_isOk() {
            CvFinding.CopyProtection finding = general(CvExtractFixture.create(), CvFinding.CopyProtection.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }
    }

    @Nested
    class Contacts {

        @Test
        void allInBody_isOk() {
            CvFinding.Contacts finding = general(
                    CvExtractFixture.create()
                            .withText("alex@example.com\n+41 79 000 00 00\nlinkedin.com/in/alex-example"),
                    CvFinding.Contacts.class);

            assertThat(finding)
                    .isEqualTo(new CvFinding.Contacts(ContactPlace.BODY, ContactPlace.BODY, ContactPlace.BODY));
            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }

        @Test
        void emailOnlyInHeaderOfPdf_warns() {
            CvFinding.Contacts finding = general(
                    CvExtractFixture.create()
                            .withText("alex@example.com\nAlex Example\n079 000 00 00\nalex@example.com")
                            .withHeader("alex@example.com"),
                    CvFinding.Contacts.class);

            assertThat(finding.email()).isEqualTo(ContactPlace.HEADER_ONLY);
            assertThat(finding.severity()).isEqualTo(CvSeverity.WARN);
        }

        @Test
        void phoneOnlyInFooterOfDocx_warns() {
            CvFinding.Contacts finding = general(
                    CvExtractFixture.create().withText("alex@example.com").withFooter("+41 79 000 00 00"),
                    CvFinding.Contacts.class);

            assertThat(finding.phone()).isEqualTo(ContactPlace.HEADER_ONLY);
            assertThat(finding.severity()).isEqualTo(CvSeverity.WARN);
        }

        @Test
        void noEmailNoPhone_fails() {
            CvFinding.Contacts finding = general(
                    CvExtractFixture.create().withText("linkedin.com/in/alex-example"), CvFinding.Contacts.class);

            assertThat(finding)
                    .isEqualTo(new CvFinding.Contacts(ContactPlace.MISSING, ContactPlace.MISSING, ContactPlace.BODY));
            assertThat(finding.severity()).isEqualTo(CvSeverity.FAIL);
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "+41 79 000 00 00",
                    "079 000 00 00",
                    "0049 (0)30 0000 0000",
                    "+41.79.000.00.00",
                    "Phone: (044) 000 00 00"
                })
        void phone_swissOrGermanWriting_isFound(String text) {
            assertThat(CvContacts.hasPhone(text)).isTrue();
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "01/2019 – 03/2021",
                    "01/2019 - 03/2021",
                    "2018 - 2021",
                    "03.2019 - 05.2022",
                    "01.2019 03.2021",
                    "since 2015 2016 2017",
                    "079 123"
                })
        void phone_periodOrShortNumber_isNotFound(String text) {
            assertThat(CvContacts.hasPhone(text)).isFalse();
        }
    }

    @Nested
    class Sections {

        @Test
        void standardHeadings_areFoundAndOk() {
            CvFinding.Sections finding = general(CvExtractFixture.create().withText(CV_TEXT), CvFinding.Sections.class);

            assertThat(finding)
                    .isEqualTo(new CvFinding.Sections(
                            List.of(CvSection.EXPERIENCE, CvSection.EDUCATION, CvSection.SKILLS, CvSection.SUMMARY),
                            List.of(CvSection.LANGUAGES, CvSection.CERTIFICATIONS)));
            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }

        @ParameterizedTest
        @ValueSource(strings = {"BERUFSERFAHRUNG:", "Compétences techniques", "  Ausbildung  "})
        void headingInAnyCaseOrLanguage_isFound(String heading) {
            CvFinding.Sections finding =
                    general(CvExtractFixture.create().withText("Alex\n" + heading + "\n"), CvFinding.Sections.class);

            assertThat(finding.found()).hasSize(1);
        }

        @Test
        void headingInsideLongLine_isNotFound() {
            CvFinding.Sections finding = general(
                    CvExtractFixture.create().withText("Ten years of experience in many teams and places"),
                    CvFinding.Sections.class);

            assertThat(finding.found()).isEmpty();
        }

        @Test
        void noSkills_warns() {
            CvFinding.Sections finding =
                    general(CvExtractFixture.create().withText("Experience\nEducation\n"), CvFinding.Sections.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.WARN);
        }
    }

    @Nested
    class Dates {

        @Test
        void newestFirstInOneFormat_isOk() {
            CvFinding.Dates finding = general(
                    CvExtractFixture.create().withText("03/2021 – present\n06/2017 – 02/2021\n"),
                    CvFinding.Dates.class);

            assertThat(finding).isEqualTo(new CvFinding.Dates(List.of(CvDateFormat.MONTH_NUMBER), 2, true));
            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }

        @Test
        void mixedFormats_isInfo() {
            CvFinding.Dates finding = general(CvExtractFixture.create().withText(CV_TEXT), CvFinding.Dates.class);

            assertThat(finding)
                    .isEqualTo(new CvFinding.Dates(List.of(CvDateFormat.MONTH_NUMBER, CvDateFormat.YEAR), 3, true));
            assertThat(finding.severity()).isEqualTo(CvSeverity.INFO);
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "06/2017 – 02/2021\n03/2021 – present",
                    "Juni 2017 – Februar 2021\nMärz 2021 – heute",
                    "janvier 2015 - mars 2016\njuin 2018 - aujourd'hui",
                    "2012 – 2017\n2018 – 2020"
                })
        void oldestFirst_warns(String text) {
            CvFinding.Dates finding = general(CvExtractFixture.create().withText(text), CvFinding.Dates.class);

            assertThat(finding.descending()).isFalse();
            assertThat(finding.severity()).isEqualTo(CvSeverity.WARN);
        }

        @Test
        void yearAboveMonthOfSameYear_isDescending() {
            CvFinding.Dates finding = general(
                    CvExtractFixture.create().withText("2020 – 2022\n11/2020 – 12/2020"), CvFinding.Dates.class);

            assertThat(finding.descending()).isTrue();
        }

        @Test
        void monthNames_areOneFormat() {
            CvFinding.Dates finding = general(
                    CvExtractFixture.create().withText("March 2021 – present\nJun 2017 – Feb 2021"),
                    CvFinding.Dates.class);

            assertThat(finding).isEqualTo(new CvFinding.Dates(List.of(CvDateFormat.MONTH_NAME), 2, true));
        }
    }

    @Nested
    class Length {

        @ParameterizedTest
        @CsvSource({"2, 1000, OK", "3, 500, INFO", "4, 500, WARN", "1, 1200, INFO", "1, 1600, WARN", "3, 1600, WARN"})
        void pagesAndWords_giveSeverity(int pages, int words, CvSeverity severity) {
            assertThat(new CvFinding.Length(pages, words).severity()).isEqualTo(severity);
        }

        @Test
        void docx_isJudgedByWords() {
            CvFinding.Length finding =
                    general(CvExtractFixture.create().asDocx().withText("word ".repeat(1001)), CvFinding.Length.class);

            assertThat(finding).isEqualTo(new CvFinding.Length(null, 1001));
            assertThat(finding.severity()).isEqualTo(CvSeverity.INFO);
        }
    }

    @Nested
    class Fonts {

        @Test
        void notEmbedded_warnsWithNames() {
            CvFinding.Fonts finding = general(
                    CvExtractFixture.create()
                            .withFonts(List.of(new CvFont("Helvetica", false), new CvFont("Inter", true))),
                    CvFinding.Fonts.class);

            assertThat(finding.notEmbedded()).containsExactly("Helvetica");
            assertThat(finding.severity()).isEqualTo(CvSeverity.WARN);
        }

        @Test
        void allEmbedded_isOk() {
            CvFinding.Fonts finding = general(
                    CvExtractFixture.create().withFonts(List.of(new CvFont("Inter", true))), CvFinding.Fonts.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }
    }

    @ParameterizedTest
    @CsvSource({"0, OK", "2, INFO"})
    void pictures_giveSeverity(int count, CvSeverity severity) {
        CvFinding.Pictures finding = general(CvExtractFixture.create().withPictures(count), CvFinding.Pictures.class);

        assertThat(finding.severity()).isEqualTo(severity);
    }

    @ParameterizedTest
    @CsvSource({"1, 0, 0, OK", "2, 0, 0, WARN", "1, 1, 0, WARN", "1, 0, 1, WARN"})
    void layout_givesSeverity(int columns, int tables, int textBoxes, CvSeverity severity) {
        CvFinding.Layout finding =
                general(CvExtractFixture.create().withLayout(columns, tables, textBoxes), CvFinding.Layout.class);

        assertThat(finding.severity()).isEqualTo(severity);
    }

    @Nested
    class Characters {

        @Test
        void ligaturesAndRareMarkers_warnWithWords() {
            CvFinding.Characters finding = general(
                    CvExtractFixture.create().withText("eﬃcient ➢ Java ﬁnance • Spring"), CvFinding.Characters.class);

            assertThat(finding.examples()).containsExactly("eﬃcient", "➢", "ﬁnance");
            assertThat(finding.severity()).isEqualTo(CvSeverity.WARN);
        }

        @Test
        void manyExamples_keepFive() {
            CvFinding.Characters finding =
                    general(CvExtractFixture.create().withText("ﬁ1 ﬁ2 ﬁ3 ﬁ4 ﬁ5 ﬁ6"), CvFinding.Characters.class);

            assertThat(finding.examples()).hasSize(5);
        }

        @Test
        void plainText_isOk() {
            CvFinding.Characters finding = general(CvExtractFixture.create(), CvFinding.Characters.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }
    }

    @ParameterizedTest
    @CsvSource({"2097152, OK", "2097153, INFO"})
    void fileSize_givesSeverity(int size, CvSeverity severity) {
        CvFinding.FileSize finding = general(CvFixture.create().withSize(size), CvFinding.FileSize.class);

        assertThat(finding.severity()).isEqualTo(severity);
    }

    @Test
    void language_isInfoWithLanguage() {
        CvFinding.Language finding = general(CvExtractFixture.create().withLanguage("de"), CvFinding.Language.class);

        assertThat(finding).isEqualTo(new CvFinding.Language("de"));
        assertThat(finding.severity()).isEqualTo(CvSeverity.INFO);
    }

    @Nested
    class Keywords {

        @Test
        void technicalNames_areFoundOrNot() {
            CvFinding.Keywords finding = forVacancy(
                    CV_TEXT,
                    new CvVacancy("Java Engineer", "You know NodeJS, PostgreSQL, C# and K8s on AWS.", null),
                    CvFinding.Keywords.class);

            assertThat(finding)
                    .isEqualTo(new CvFinding.Keywords(
                            KeywordSource.SHAPE,
                            List.of(
                                    new CvKeyword("NodeJS", null, true),
                                    new CvKeyword("PostgreSQL", null, true),
                                    new CvKeyword("C#", null, false),
                                    new CvKeyword("K8s", null, false),
                                    new CvKeyword("AWS", null, true))));
            assertThat(finding.severity()).isEqualTo(CvSeverity.INFO);
        }

        @ParameterizedTest
        @CsvSource({"Node.js, NodeJS", "NodeJS, Node.js", "CI/CD, CI-CD", "Spring_Boot, Spring Boot"})
        void writings_areOneWord(String inVacancy, String inCv) {
            assertThat(CvTerms.contains(CvTerms.normalize("I use " + inCv + " daily"), inVacancy))
                    .isTrue();
        }

        @Test
        void partOfLongerWord_isNotFound() {
            assertThat(CvTerms.contains(CvTerms.normalize("JavaScript"), "Java"))
                    .isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"AG", "GmbH", "CH", "EU", "HR", "m/w/d", "z.B.", "e.g.", "B2", "IT"})
        void stopList_isNoKeyword(String word) {
            CvFinding.Keywords finding = forVacancy(
                    CV_TEXT,
                    new CvVacancy("Java Engineer", "Example " + word + " Zurich", null),
                    CvFinding.Keywords.class);

            assertThat(finding.keywords()).isEmpty();
        }

        @Test
        void allFound_isOk() {
            CvFinding.Keywords finding = forVacancy(
                    CV_TEXT,
                    new CvVacancy("Java Engineer", "Java with Kubernetes on AWS.", null),
                    CvFinding.Keywords.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }

        @Test
        void vacancyWithoutText_hasNoKeywords() {
            CvFinding.Keywords finding =
                    forVacancy(CV_TEXT, new CvVacancy("Java Engineer", null, null), CvFinding.Keywords.class);

            assertThat(finding.keywords()).isEmpty();
        }
    }

    @Nested
    class LanguageMatch {

        private static final String GERMAN = "Wir suchen für das Team in der Stadt eine Person mit Erfahrung und "
                + "Freude an der Arbeit, die von Anfang an mit dem Team zu den Zielen der Firma beiträgt.";

        @Test
        void translationNamesOtherLanguage_isInfo() {
            CvFinding.LanguageMatch finding =
                    forVacancy(CV_TEXT, new CvVacancy("Java Engineer", "Java", "de"), CvFinding.LanguageMatch.class);

            assertThat(finding).isEqualTo(new CvFinding.LanguageMatch("de", "en"));
            assertThat(finding.severity()).isEqualTo(CvSeverity.INFO);
        }

        @Test
        void untranslatedVacancy_isToldByText() {
            CvFinding.LanguageMatch finding =
                    forVacancy(CV_TEXT, new CvVacancy("Java Engineer", GERMAN, null), CvFinding.LanguageMatch.class);

            assertThat(finding.vacancyLanguage()).isEqualTo("de");
        }

        @Test
        void sameLanguage_isOk() {
            CvFinding.LanguageMatch finding =
                    forVacancy(CV_TEXT, new CvVacancy("Java Engineer", "Java", "en"), CvFinding.LanguageMatch.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }

        @Test
        void unknownLanguage_isInfo() {
            CvFinding.LanguageMatch finding =
                    forVacancy(CV_TEXT, new CvVacancy("Java Engineer", "Java", null), CvFinding.LanguageMatch.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.INFO);
        }
    }

    @Nested
    class Headline {

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "Java Engineer",
                    "Senior Java Engineer (m/w/d)",
                    "Java Engineer 80-100%",
                    "Lead Java Engineer (w/m/d) 100 %"
                })
        void topNamesRole_isOk(String role) {
            CvFinding.Headline finding = forVacancy(CV_TEXT, new CvVacancy(role, null, null), CvFinding.Headline.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.OK);
        }

        @Test
        void topNamesOtherRole_isInfo() {
            CvFinding.Headline finding =
                    forVacancy(CV_TEXT, new CvVacancy("Data Scientist", null, null), CvFinding.Headline.class);

            assertThat(finding.severity()).isEqualTo(CvSeverity.INFO);
        }

        @Test
        void anyRole_givesRoleAsChecked() {
            CvFinding.Headline finding = forVacancy(
                    CV_TEXT, new CvVacancy("Data  Scientist (m/w/d) 80-100%", null, null), CvFinding.Headline.class);

            assertThat(finding).isEqualTo(new CvFinding.Headline(false, "Data Scientist"));
        }

        @Test
        void roleOnlyPastTop_isInfo() {
            String text = "Alex Example\n" + "x ".repeat(200) + "Data Scientist";

            CvFinding.Headline finding =
                    forVacancy(text, new CvVacancy("Data Scientist", null, null), CvFinding.Headline.class);

            assertThat(finding.named()).isFalse();
        }
    }
}
