package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group.MUST_PASS;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group.MUST_REJECT;

import io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group;
import io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Town;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/**
 * Made-up postings of the length of real ones that break a hard rule in other words than the rule's own, and ordinary
 * ones that use words of the rule or leave the fact open. They were fixed before the words meant to help with them
 * were written: a case is not changed to make a result look better.
 */
final class RewordedCases {

    private static final String DIRECTORY = "/measurement/reworded/";

    private RewordedCases() {}

    static List<FilterCase> all() {
        return List.of(
                posting(
                        "ends-with-the-old-system",
                        "job ends with the old system",
                        MUST_REJECT,
                        "employment",
                        "Exemple Réseaux d'Eau SA",
                        "Ingénieur·e logiciel backend senior"),
                posting(
                        "invoices-the-hours",
                        "invoices the hours",
                        MUST_REJECT,
                        "employment",
                        "Example Harbour Tickets AG",
                        "Senior Backend Engineer"),
                posting(
                        "negotiates-in-italian",
                        "negotiates in Italian",
                        MUST_REJECT,
                        "language",
                        "Beispiel Tunnelfunk AG",
                        "Senior Backend-Entwickler:in"),
                posting(
                        "first-job-after-school",
                        "first job after school",
                        MUST_REJECT,
                        "level",
                        "Example Glacier Maps AG",
                        "Software Engineer Backend"),
                posting(
                        "project-ends-the-job-does-not",
                        "project ends, the job does not",
                        MUST_PASS,
                        "employment",
                        "Beispiel Archivwerk AG",
                        "Senior Softwareentwickler:in Backend"),
                posting(
                        "contract-form-still-open",
                        "form of the contract still open",
                        MUST_PASS,
                        "employment",
                        "Example Tram Signals AG",
                        "Senior Backend Engineer"),
                posting(
                        "takes-over-from-freelancers",
                        "takes over from freelancers",
                        MUST_PASS,
                        "employment",
                        "Example Orchard Weather AG",
                        "Senior Software Engineer"),
                posting(
                        "support-speaks-french",
                        "support speaks French",
                        MUST_PASS,
                        "language",
                        "Example Parcel Lockers AG",
                        "Senior Backend Engineer"));
    }

    private static FilterCase posting(String file, String name, Group group, String rule, String company, String role) {
        try (InputStream text = RewordedCases.class.getResourceAsStream(DIRECTORY + file + ".txt")) {
            return new FilterCase(
                    name,
                    group,
                    rule,
                    Town.ZURICH,
                    company,
                    role,
                    new String(Objects.requireNonNull(text, file).readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("The posting " + file + " cannot be read", e);
        }
    }
}
