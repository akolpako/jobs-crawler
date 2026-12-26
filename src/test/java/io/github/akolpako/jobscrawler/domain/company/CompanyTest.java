package io.github.akolpako.jobscrawler.domain.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.company.Company.Brief;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CompanyTest {

    private static final String LOGO = "https://media.jobs.ch/images/1";
    private static final String OTHER_LOGO = "https://media.jobs.ch/images/2";
    private static final Instant AT = Instant.parse("2026-11-20T08:00:00Z");

    private static final CompanyNames NAMES = new CompanyNames(List.of("AG", "SA", "GmbH"));
    private static final LocalDate TODAY = LocalDate.of(2027, 2, 15);

    private static RedFlag redFlag(String fact, YearMonth date) {
        return new RedFlag(fact, "https://news.example.com/" + date, date);
    }

    @Test
    void named_newName_knowsNothingElse() {
        Company company = Company.named("Example AG");

        assertThat(company)
                .isEqualTo(
                        CompanyFixture.create().unsaved().withName("Example AG").build());
    }

    @Test
    void new_blankAlias_throws() {
        CompanyFixture fixture = CompanyFixture.create().withAliases("Muster Post", " ");

        assertThatThrownBy(fixture::build)
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("alias must not be blank");
    }

    @Nested
    class KnownAs {

        private final Company company = CompanyFixture.create()
                .withName("Example Post AG")
                .withAliases("Muster Post", "Gelbe Post")
                .build();

        @ParameterizedTest
        @ValueSource(strings = {"Example Post", "EXAMPLE POST SA", "Muster Post AG", "gelbe post"})
        void knownAs_nameOrAliasWrittenDifferently_isKnown(String name) {
            boolean known = company.knownAs(name, NAMES);

            assertThat(known).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Postquelle AG", "Post", "Example"})
        void knownAs_otherName_isNotKnown(String name) {
            boolean known = company.knownAs(name, NAMES);

            assertThat(known).isFalse();
        }
    }

    @Nested
    class RedFlags {

        private final RedFlag layoffs = redFlag("Cut 200 jobs", YearMonth.of(2026, 3));
        private final RedFlag loss = redFlag("Annual loss", YearMonth.of(2026, 2));
        private final Company company =
                CompanyFixture.create().withRedFlags(layoffs, loss).build();

        @Test
        void recentRedFlags_flagsOfDifferentAge_keepsYoungerThanTwelveMonths() {
            List<RedFlag> recent = company.recentRedFlags(TODAY);

            assertThat(recent).containsExactly(layoffs);
        }

        @Test
        void hasRecentRedFlag_onlyOldFlags_isFalse() {
            boolean recent = company.hasRecentRedFlag(LocalDate.of(2027, 3, 1));

            assertThat(recent).isFalse();
        }

        @Test
        void hasRecentRedFlag_noFlags_isFalse() {
            boolean recent = CompanyFixture.create().build().hasRecentRedFlag(TODAY);

            assertThat(recent).isFalse();
        }

        @Test
        void recent_futureDate_isRecent() {
            boolean recent =
                    redFlag("Announced restructuring", YearMonth.of(2027, 6)).recent(TODAY);

            assertThat(recent).isTrue();
        }
    }

    @Nested
    class ReapplyWait {

        @ParameterizedTest
        @CsvSource({"2027-02-16, true", "2027-02-15, false", "2027-02-14, false"})
        void reapplyWait_reapplyAfter_waitsUntilThatDate(LocalDate reapplyAfter, boolean expected) {
            Company company =
                    CompanyFixture.create().withReapplyAfter(reapplyAfter).build();

            boolean wait = company.reapplyWait(TODAY);

            assertThat(wait).isEqualTo(expected);
        }

        @Test
        void reapplyWait_noDate_doesNotWait() {
            boolean wait = CompanyFixture.create().build().reapplyWait(TODAY);

            assertThat(wait).isFalse();
        }
    }

    @ParameterizedTest
    @CsvSource({"2026-11-15, false", "2026-11-16, true"})
    void stale_briefChecked15August_staleAfterThreeMonths(LocalDate today, boolean expected) {
        Brief brief = new Brief("## Summary\nPayments provider.", LocalDate.of(2026, 8, 15));

        boolean stale = brief.stale(today);

        assertThat(stale).isEqualTo(expected);
    }

    @Nested
    class BriefSources {

        private static final LocalDate CHECKED = LocalDate.of(2026, 8, 15);
        private static final WebPage NEWS = new WebPage("https://example.com/news", "News");

        @ParameterizedTest
        @ValueSource(strings = {"oai-weather", "ftp://example.com/file", "javascript:alert(1)", "https:news", ""})
        void brief_sourceThatIsNoWebAddress_isLeftOut(String url) {
            Brief brief = new Brief("## Summary", CHECKED, List.of(new WebPage(url, null), NEWS));

            assertThat(brief.sources()).containsExactly(NEWS);
        }

        @Test
        void brief_sameAddressTwice_keepsTheFirst() {
            WebPage about = new WebPage("http://example.com/about", null);

            Brief brief = new Brief(
                    "## Summary", CHECKED, List.of(NEWS, about, new WebPage("https://example.com/news", "Again")));

            assertThat(brief.sources()).containsExactly(NEWS, about);
        }

        @Test
        void brief_moreSourcesThanTheCap_keepsTheFirstOnes() {
            List<WebPage> pages = IntStream.range(0, Brief.MAX_SOURCES + 5)
                    .mapToObj(number -> new WebPage("https://example.com/" + number, null))
                    .toList();

            Brief brief = new Brief("## Summary", CHECKED, pages);

            assertThat(brief.sources()).containsExactlyElementsOf(pages.subList(0, Brief.MAX_SOURCES));
        }

        @Test
        void webPage_blankTitle_hasNone() {
            assertThat(new WebPage("https://example.com", "  ").title()).isNull();
        }
    }

    @Test
    void mergedWith_otherFilled_takesWhatThisLeavesEmpty() {
        Company keep = CompanyFixture.create().withName("Example AG").build();
        Company other = CompanyFixture.create()
                .withName("Example Schweiz")
                .withBlocked("Consulting")
                .withWatch()
                .withInterviewStyle(Company.InterviewStyle.LEETCODE)
                .withReapplyAfter(LocalDate.of(2027, 3, 1))
                .build();

        Company merged = keep.mergedWith(other);

        assertThat(merged)
                .extracting(
                        Company::name,
                        Company::blocked,
                        Company::watched,
                        Company::interviewStyle,
                        Company::reapplyAfter)
                .containsExactly(
                        "Example AG",
                        new Company.Block("Consulting"),
                        true,
                        Company.InterviewStyle.LEETCODE,
                        LocalDate.of(2027, 3, 1));
    }

    @Test
    void mergedWith_bothFilled_keepsThisAndTheLaterWait() {
        Company keep = CompanyFixture.create()
                .withName("Example AG")
                .withBlocked("Agency")
                .withReapplyAfter(LocalDate.of(2027, 6, 1))
                .build();
        Company other = CompanyFixture.create()
                .withName("Example Schweiz")
                .withBlocked("Consulting")
                .withReapplyAfter(LocalDate.of(2027, 3, 1))
                .build();

        Company merged = keep.mergedWith(other);

        assertThat(merged)
                .extracting(Company::blocked, Company::reapplyAfter)
                .containsExactly(new Company.Block("Agency"), LocalDate.of(2027, 6, 1));
    }

    @Test
    void mergedWith_thisHoldsALogo_keepsIt() {
        Company keep = CompanyFixture.create().withLogoStored(LOGO, AT).build();
        Company other = CompanyFixture.create()
                .withName("Example Schweiz")
                .withLogoStored(OTHER_LOGO, AT)
                .build();

        Company merged = keep.mergedWith(other);

        assertThat(merged.logo()).isEqualTo(new CompanyLogo.Stored(LOGO, AT));
    }

    @Test
    void mergedWith_thisHoldsNoLogo_knowsNothingOfALogo() {
        Company keep = CompanyFixture.create()
                .withLogoRefused(LOGO, "the file is an SVG", AT)
                .build();
        Company other = CompanyFixture.create()
                .withName("Example Schweiz")
                .withLogoStored(OTHER_LOGO, AT)
                .build();

        Company merged = keep.mergedWith(other);

        assertThat(merged.logo()).isEqualTo(CompanyLogo.NONE);
    }

    @Test
    void asConfig_logoStored_leavesItOut() {
        Company company = CompanyFixture.create().withLogoStored(LOGO, AT).build();

        assertThat(company.asConfig().logo()).isEqualTo(CompanyLogo.NONE);
    }

    @Test
    void mergedWith_aliasesDifferingInCase_areKeptOnce() {
        Company keep = CompanyFixture.create()
                .withName("Example AG")
                .withAliases("Example")
                .build();
        Company other = CompanyFixture.create()
                .withName("EXAMPLE ag")
                .withAliases("example", "Beispiel")
                .build();

        assertThat(keep.mergedWith(other).aliases()).containsExactly("Example", "Beispiel");
    }

    @Nested
    class UserFields {

        private static CompanyEdit renamedTo(String name, String... aliases) {
            return new CompanyEdit(name, List.of(aliases), null, false, null);
        }

        @Test
        void withUserFields_newName_keepsOldNameAsAlias() {
            Company company = CompanyFixture.create()
                    .withName("Example Post AG")
                    .withAliases("Muster Post")
                    .build();

            Company renamed = company.withUserFields(renamedTo("Gelbe Post AG", "Muster Post"), 0L);

            assertThat(renamed.aliases()).containsExactly("Muster Post", "Example Post AG");
        }

        @Test
        void withUserFields_nameChangedInCaseOnly_addsNoAlias() {
            Company company =
                    CompanyFixture.create().withName("Example Post AG").build();

            Company renamed = company.withUserFields(renamedTo("EXAMPLE POST AG"), 0L);

            assertThat(renamed.aliases()).isEmpty();
        }

        @Test
        void withUserFields_renamedBack_keepsTheSecondNameOnly() {
            Company company =
                    CompanyFixture.create().withName("Example Post AG").build();
            Company renamed = company.withUserFields(renamedTo("Gelbe Post AG"), 0L);

            Company back = renamed.withUserFields(renamedTo("Example Post AG", "Example Post AG"), 1L);

            assertThat(back.aliases()).containsExactly("Gelbe Post AG");
        }

        @Test
        void withUserFields_renamedToOwnAlias_swapsNameAndAlias() {
            Company company = CompanyFixture.create()
                    .withName("Example Post AG")
                    .withAliases("Gelbe Post")
                    .build();

            Company renamed = company.withUserFields(renamedTo("gelbe post", "Gelbe Post"), 0L);

            assertThat(renamed)
                    .extracting(Company::name, Company::aliases)
                    .containsExactly("gelbe post", List.of("Example Post AG"));
        }

        @Test
        void withUserFields_sameNameWithoutAlias_letsTheAliasGo() {
            Company company = CompanyFixture.create()
                    .withName("Example Post AG")
                    .withAliases("Gelbe Post AG")
                    .build();

            Company saved = company.withUserFields(renamedTo("Example Post AG"), 0L);

            assertThat(saved.aliases()).isEmpty();
        }
    }
}
