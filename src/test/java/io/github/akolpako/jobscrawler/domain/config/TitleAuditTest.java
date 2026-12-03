package io.github.akolpako.jobscrawler.domain.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TitleAuditTest {

    private static final TitleRules RULES =
            new TitleRules(List.of("java", "engineer", "kotlin"), List.of("junior", "intern"), List.of("staff"));

    private static StoredTitle title(String id, String title, TitleOutcome outcome) {
        return new StoredTitle(id, title, outcome);
    }

    private static StoredTitle title(String id, String title) {
        return title(id, title, TitleOutcome.UNRATED);
    }

    @Nested
    class PassWords {

        @Test
        void of_titleWithOnePassWord_countsItUnique() {
            List<StoredTitle> titles = List.of(title("v1", "Java Developer"), title("v2", "Java Engineer"));

            TitleAudit audit = TitleAudit.of(RULES, titles);

            assertThat(audit.pass())
                    .containsExactly(
                            new PassWordUse("java", 2, 1, new TitleOutcomes(0, 0, 0, 0, 2)),
                            new PassWordUse("engineer", 1, 0, new TitleOutcomes(0, 0, 0, 0, 1)),
                            new PassWordUse("kotlin", 0, 0, TitleOutcomes.NONE));
        }

        @Test
        void of_rejectedTitleWithPassWord_isNotCountedAsPassed() {
            List<StoredTitle> titles = List.of(title("v1", "Junior Java Developer"));

            TitleAudit audit = TitleAudit.of(RULES, titles);

            assertThat(audit.pass()).first().isEqualTo(new PassWordUse("java", 0, 0, TitleOutcomes.NONE));
        }

        @Test
        void of_overriddenFailWord_countsThePassWord() {
            List<StoredTitle> titles = List.of(title("v1", "Staff Junior Java Developer", TitleOutcome.GREEN));

            TitleAudit audit = TitleAudit.of(RULES, titles);

            assertThat(audit.pass()).first().isEqualTo(new PassWordUse("java", 1, 1, new TitleOutcomes(1, 0, 0, 0, 0)));
        }

        @Test
        void of_outcomesOfPassedVacancies_areCountedByOutcome() {
            List<StoredTitle> titles = List.of(
                    title("v1", "Java Developer", TitleOutcome.GREEN),
                    title("v2", "Java Architect", TitleOutcome.YELLOW),
                    title("v3", "Java Lead", TitleOutcome.RED),
                    title("v4", "Java Consultant", TitleOutcome.RED),
                    title("v5", "Java Tester", TitleOutcome.FILTERED));

            TitleAudit audit = TitleAudit.of(RULES, titles);

            assertThat(audit.pass())
                    .first()
                    .extracting(PassWordUse::outcomes)
                    .isEqualTo(new TitleOutcomes(1, 1, 2, 1, 0));
        }

        @Test
        void of_wordListedTwice_isOneLine() {
            TitleRules rules = new TitleRules(List.of("java", "java"), List.of(), List.of());

            TitleAudit audit = TitleAudit.of(rules, List.of(title("v1", "Java Developer")));

            assertThat(audit.pass()).containsExactly(new PassWordUse("java", 1, 1, new TitleOutcomes(0, 0, 0, 0, 1)));
        }
    }

    @Nested
    class FailWords {

        @Test
        void of_titleWithOneFailWord_countsItSole() {
            List<StoredTitle> titles =
                    List.of(title("v1", "Junior Java Developer"), title("v2", "Junior Intern Java Developer"));

            TitleAudit audit = TitleAudit.of(RULES, titles);

            assertThat(audit.fail()).containsExactly(new FailWordUse("junior", 2, 1), new FailWordUse("intern", 1, 0));
        }

        @Test
        void of_titleWithoutPassWord_isNotCountedForItsFailWord() {
            List<StoredTitle> titles = List.of(title("v1", "Junior Product Owner"));

            TitleAudit audit = TitleAudit.of(RULES, titles);

            assertThat(audit.fail()).first().isEqualTo(new FailWordUse("junior", 0, 0));
        }

        @Test
        void of_overriddenFailWord_isNotCounted() {
            List<StoredTitle> titles = List.of(title("v1", "Staff Junior Java Developer"));

            TitleAudit audit = TitleAudit.of(RULES, titles);

            assertThat(audit.fail()).first().isEqualTo(new FailWordUse("junior", 0, 0));
        }
    }

    @Nested
    class NearPasses {

        @Test
        void of_titlesDroppedOnlyByFailWords_areListedByTitle() {
            List<StoredTitle> titles = List.of(
                    title("v1", "Junior Java Developer"),
                    title("v2", "Intern Junior Kotlin Engineer"),
                    title("v3", "Junior Product Owner"),
                    title("v4", "Staff Junior Java Developer"),
                    title("v5", "Java Developer"));

            TitleAudit audit = TitleAudit.of(RULES, titles);

            assertThat(audit.nearPasses())
                    .containsExactly(
                            new NearPass(
                                    "v2",
                                    "Intern Junior Kotlin Engineer",
                                    List.of("engineer", "kotlin"),
                                    List.of("junior", "intern")),
                            new NearPass("v1", "Junior Java Developer", List.of("java"), List.of("junior")));
        }
    }

    @Test
    void of_mixedTitles_countsJudgedAndPassing() {
        List<StoredTitle> titles = List.of(
                title("v1", "Java Developer"), title("v2", "Junior Java Developer"), title("v3", "Product Owner"));

        TitleAudit audit = TitleAudit.of(RULES, titles);

        assertThat(audit).extracting(TitleAudit::titles, TitleAudit::passing).containsExactly(3, 1);
    }
}
