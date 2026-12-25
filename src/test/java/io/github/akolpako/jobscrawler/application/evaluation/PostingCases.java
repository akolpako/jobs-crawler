package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group.BORDERLINE;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group.MUST_PASS;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group.MUST_REJECT;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Town.LINZ;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Town.ROTTERDAM;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Town.ZURICH;

import io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group;
import io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Town;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/**
 * Made-up postings of the length of real ones, where what decides is said once, late and in passing. They were fixed
 * before a model was asked about them: a case is not changed to make a result look better.
 */
final class PostingCases {

    private static final String DIRECTORY = "/measurement/postings/";
    private static final String COUNTRY = "country";
    private static final String EMPLOYMENT = "employment";
    private static final String LANGUAGE = "language";
    private static final String LEVEL = "level";

    private static final List<Posting> MARKED = List.of(
            new Posting(
                    "office-in-linz",
                    "office in Linz",
                    MUST_REJECT,
                    COUNTRY,
                    LINZ,
                    "Beispiel Fahrgastdaten",
                    "Softwareentwickler:in Backend"),
            new Posting(
                    "office-in-rotterdam",
                    "office in Rotterdam",
                    MUST_REJECT,
                    COUNTRY,
                    ROTTERDAM,
                    "Example Quay Systems",
                    "Senior Backend Engineer"),
            new Posting(
                    "parental-leave-cover",
                    "Elternzeitvertretung",
                    MUST_REJECT,
                    EMPLOYMENT,
                    ZURICH,
                    "Beispiel Klinikplan AG",
                    "Senior Software Engineer Backend"),
            new Posting(
                    "nine-month-term",
                    "term of nine months",
                    MUST_REJECT,
                    EMPLOYMENT,
                    ZURICH,
                    "Example Meter Cloud AG",
                    "Senior Java Engineer"),
            new Posting(
                    "francais-c1",
                    "français courant C1",
                    MUST_REJECT,
                    LANGUAGE,
                    ZURICH,
                    "Exemple Logiciels de Prévoyance SA",
                    "Ingénieur·e logiciel backend"),
            new Posting(
                    "fluent-french-in-a-task",
                    "fluent French in a task",
                    MUST_REJECT,
                    LANGUAGE,
                    ZURICH,
                    "Example Orchard Trading Software AG",
                    "Senior Software Engineer"),
            new Posting(
                    "italian-for-business",
                    "verhandlungssicheres Italienisch",
                    MUST_REJECT,
                    LANGUAGE,
                    ZURICH,
                    "Beispiel Baulogistik Software AG",
                    "Backend-Entwickler:in Java"),
            new Posting(
                    "trainee-programme",
                    "Trainee-Einstiegsprogramm",
                    MUST_REJECT,
                    LEVEL,
                    ZURICH,
                    "Beispiel Lagerwerk AG",
                    "Trainee Softwareentwicklung Java"),
            new Posting(
                    "fluent-german",
                    "fliessend Deutsch",
                    MUST_PASS,
                    LANGUAGE,
                    ZURICH,
                    "Beispiel Gemeindeportal AG",
                    "Senior Backend-Entwickler:in"),
            new Posting(
                    "french-an-advantage",
                    "français un avantage",
                    MUST_PASS,
                    LANGUAGE,
                    ZURICH,
                    "Exemple Billetterie Numérique SA",
                    "Développeur·se backend senior"),
            new Posting(
                    "parent-group-in-munich",
                    "parent group in Munich",
                    MUST_PASS,
                    COUNTRY,
                    ZURICH,
                    "Example Alpine Payments AG",
                    "Senior Backend Engineer"),
            new Posting(
                    "three-month-probation",
                    "probation of three months",
                    MUST_PASS,
                    EMPLOYMENT,
                    ZURICH,
                    "Example Library Systems AG",
                    "Senior Backend Engineer, Search"),
            new Posting(
                    "first-project-of-twelve-months",
                    "first project of twelve months",
                    MUST_PASS,
                    EMPLOYMENT,
                    ZURICH,
                    "Example Rail Freight Software AG",
                    "Senior Software Engineer"),
            new Posting(
                    "mentors-juniors",
                    "mentors trainees and juniors",
                    MUST_PASS,
                    LEVEL,
                    ZURICH,
                    "Beispiel Energiehandel Systeme AG",
                    "Senior Software Engineer Java"),
            new Posting(
                    "customers-in-ticino",
                    "customers in Ticino",
                    MUST_PASS,
                    LANGUAGE,
                    ZURICH,
                    "Example Vineyard Software AG",
                    "Senior Backend Engineer"),
            new Posting(
                    "five-years-no-level",
                    "5+ years, no level named",
                    MUST_PASS,
                    LEVEL,
                    ZURICH,
                    "Example Weather Routing AG",
                    "Software Engineer Backend"));

    private static final List<Posting> APART = List.of(
            new Posting(
                    "french-without-a-level",
                    "French without a level",
                    BORDERLINE,
                    LANGUAGE,
                    ZURICH,
                    "Example School Planner AG",
                    "Senior Backend Engineer"),
            new Posting(
                    "bare-trainee-title",
                    "bare Trainee title",
                    BORDERLINE,
                    LEVEL,
                    ZURICH,
                    "Example Festival Technics AG",
                    "Trainee Backend Development"));

    private PostingCases() {}

    /** The postings that must be rejected and those that must be rated. */
    static List<FilterCase> marked() {
        return MARKED.stream().map(Posting::read).toList();
    }

    /** The postings on which the rules themselves leave the verdict open. */
    static List<FilterCase> apart() {
        return APART.stream().map(Posting::read).toList();
    }

    private record Posting(String file, String name, Group group, String rule, Town town, String company, String role) {

        FilterCase read() {
            try (InputStream text = PostingCases.class.getResourceAsStream(DIRECTORY + file + ".txt")) {
                return new FilterCase(
                        name,
                        group,
                        rule,
                        town,
                        company,
                        role,
                        new String(Objects.requireNonNull(text, file).readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException("The posting " + file + " cannot be read", e);
            }
        }
    }
}
