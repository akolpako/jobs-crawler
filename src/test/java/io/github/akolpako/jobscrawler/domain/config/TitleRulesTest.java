package io.github.akolpako.jobscrawler.domain.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TitleRulesTest {

    private static final TitleRules RULES = new TitleRules(
            List.of("java", "software", "developer", "entwickler", "engineer", "tech lead"),
            List.of(
                    "junior",
                    "intern",
                    "praktik*",
                    "test*",
                    "frontend*",
                    "devops",
                    "data engineer",
                    "c++",
                    "c#",
                    ".net"),
            List.of("java"));

    @Nested
    class PassWords {

        @ParameterizedTest
        @ValueSource(strings = {"Softwareentwickler", "Senior Software Engineer", "Backend-Developer (m/w/d)"})
        void passes_passWordInsideWord_passes(String title) {
            boolean passes = RULES.passes(title);

            assertThat(passes).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Product Owner", "Scrum Master", "Head of IT"})
        void passes_noPassWord_rejects(String title) {
            boolean passes = RULES.passes(title);

            assertThat(passes).isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"TECH LEAD", "Tech  Lead", "Tech Lead", " tech lead "})
        void passes_phraseWithOtherCaseOrSpacing_passes(String title) {
            boolean passes = RULES.passes(title);

            assertThat(passes).isTrue();
        }
    }

    @Nested
    class FailWords {

        @ParameterizedTest
        @ValueSource(
                strings = {"Software Engineer Intern", "Junior Developer", "Senior DevOps Engineer", "Big Data Engineer"
                })
        void passes_failWordAsWholeWord_rejects(String title) {
            boolean passes = RULES.passes(title);

            assertThat(passes).isFalse();
        }

        @ParameterizedTest
        @ValueSource(
                strings = {"International Software Engineer", "Contest Platform Engineer", "Data Engineering Lead"})
        void passes_failWordOnlyInsideAnotherWord_passes(String title) {
            boolean passes = RULES.passes(title);

            assertThat(passes).isTrue();
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "Praktikum Softwareentwicklung",
                    "Praktikant Software",
                    "Software Tester",
                    "Frontend-Developer"
                })
        void passes_titleStartsWordWithPrefixWord_rejects(String title) {
            boolean passes = RULES.passes(title);

            assertThat(passes).isFalse();
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "Senior C++ Engineer",
                    "C++/Qt Developer",
                    "C# Developer",
                    "Software Engineer C#/.NET",
                    ".NET Developer",
                    "ASP.NET Software Engineer"
                })
        void passes_failWordWithPunctuation_rejects(String title) {
            boolean passes = RULES.passes(title);

            assertThat(passes).isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Senior C Developer", "Software Engineer, Planet Team", "Developer C+"})
        void passes_titleOnlyResemblesFailWordWithPunctuation_passes(String title) {
            boolean passes = RULES.passes(title);

            assertThat(passes).isTrue();
        }
    }

    @Nested
    class Overrides {

        @Test
        void passes_overrideWordWithFailWord_passes() {
            boolean passes = RULES.passes("Senior Java DevOps Engineer");

            assertThat(passes).isTrue();
        }

        @Test
        void passes_overrideWordOnlyInsideAnotherWord_rejects() {
            boolean passes = RULES.passes("JavaScript Frontend Developer");

            assertThat(passes).isFalse();
        }
    }

    @Nested
    class Verdict {

        @Test
        void check_overriddenFailWord_namesAllThreeWords() {
            TitleVerdict verdict = RULES.check("Senior Java DevOps Engineer");

            assertThat(verdict)
                    .isEqualTo(new TitleVerdict(List.of("java", "engineer"), List.of("devops"), List.of("java")));
        }

        @Test
        void check_prefixFailWord_namesRuleAsWritten() {
            TitleVerdict verdict = RULES.check("Software Tester");

            assertThat(verdict).isEqualTo(new TitleVerdict(List.of("software"), List.of("test*"), List.of()));
        }

        @Test
        void check_severalWordsOfEachList_namesAllInRuleOrder() {
            TitleRules rules = new TitleRules(
                    List.of("java", "engineer", "go"), List.of("junior", "intern", "lead"), List.of("java", "spring"));

            TitleVerdict verdict = rules.check("Intern Junior Java Spring Engineer");

            assertThat(verdict)
                    .isEqualTo(new TitleVerdict(
                            List.of("java", "engineer"), List.of("junior", "intern"), List.of("java", "spring")));
        }

        @Test
        void check_noWordMatches_namesNothing() {
            TitleVerdict verdict = RULES.check("Product Owner");

            assertThat(verdict).isEqualTo(new TitleVerdict(List.of(), List.of(), List.of()));
        }
    }

    @Nested
    class Validation {

        @ParameterizedTest
        @ValueSource(strings = {"", " ", "*", "pr*aktik", "praktik**"})
        void constructor_invalidWord_throws(String word) {
            List<String> fail = List.of(word);

            assertThatThrownBy(() -> new TitleRules(List.of("java"), fail, List.of()))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("fail");
        }

        @Test
        void constructor_mixedCaseWord_keepsWordAsWritten() {
            TitleRules rules = new TitleRules(List.of("Java"), List.of("Junior"), List.of());

            assertThat(rules.check("junior java developer"))
                    .isEqualTo(new TitleVerdict(List.of("Java"), List.of("Junior"), List.of()));
        }
    }
}
