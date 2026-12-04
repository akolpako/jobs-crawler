package io.github.akolpako.jobscrawler.domain.duplicate;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The words in languages that the check for duplicates reads. A level word too many errs on the safe side: it
 * forbids a merge, and the pair stays linked.
 *
 * @param levelWords      words of a title that say its level ({@code junior}, {@code senior}, {@code lead}); two
 *                        titles that both have some and not the same are two vacancies
 * @param referenceLabels what a text writes before the employer's number of the vacancy ({@code Job ID},
 *                        {@code Referenznummer}); compared without case
 */
public record DuplicateWords(List<String> levelWords, List<String> referenceLabels) {

    public static final List<String> DEFAULT_LEVEL_WORDS = List.of(
            "intern",
            "internship",
            "praktikant",
            "praktikum",
            "werkstudent",
            "trainee",
            "apprentice",
            "stagiaire",
            "stage",
            "stagista",
            "junior",
            "jr",
            "senior",
            "sr",
            "expert",
            "experte",
            "lead",
            "leiter",
            "principal",
            "staff",
            "head");

    public static final List<String> DEFAULT_REFERENCE_LABELS = List.of(
            "Referenznummer",
            "Referenznr",
            "Ref. Number",
            "Reference Number",
            "Ref.",
            "Referenz",
            "Job ID",
            "Job-ID",
            "Req ID",
            "Requisition ID",
            "Stellen-ID",
            "Kennziffer",
            "Job-Nr",
            "Numéro de référence",
            "Réf.",
            "Riferimento");

    public DuplicateWords {
        levelWords = distinct(levelWords, "dedupLevelWords");
        referenceLabels = distinct(referenceLabels, "dedupReferenceLabels");
        if (levelWords.stream().anyMatch(word -> TextWords.of(word).size() != 1)) {
            throw new InvalidValueException(DuplicateRefusal.SINGLE_LEVEL_WORDS.with());
        }
    }

    public static DuplicateWords defaults() {
        return new DuplicateWords(DEFAULT_LEVEL_WORDS, DEFAULT_REFERENCE_LABELS);
    }

    private static List<String> distinct(List<String> values, String name) {
        Set<String> seen = new HashSet<>();
        List<String> stripped = values.stream()
                .map(value -> {
                    if (value == null || value.isBlank()) {
                        throw new InvalidValueException(DuplicateRefusal.BLANK_ENTRY.with(name));
                    }
                    return value.strip();
                })
                .toList();
        if (!stripped.stream().allMatch(value -> seen.add(value.toLowerCase(Locale.ROOT)))) {
            throw new InvalidValueException(DuplicateRefusal.REPEATED_ENTRY.with(name));
        }
        return stripped;
    }
}
