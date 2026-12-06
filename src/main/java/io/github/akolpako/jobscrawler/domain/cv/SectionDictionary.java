package io.github.akolpako.jobscrawler.domain.cv;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * The headings of the standard sections in English, German and French. A line of the CV is a heading when, without
 * its punctuation, it is one of them and has at most {@link #MAX_WORDS} words.
 */
public final class SectionDictionary {

    static final int MAX_WORDS = 5;

    private static final Pattern PUNCTUATION = Pattern.compile("[\\p{P}\\p{S}&&[^']]+");

    private final Map<CvSection, Set<String>> headings;

    /** @param headings for each section its headings in any case; every section has at least one */
    public SectionDictionary(Map<CvSection, ? extends Iterable<String>> headings) {
        Map<CvSection, Set<String>> normalized = new EnumMap<>(CvSection.class);
        for (CvSection section : CvSection.values()) {
            Iterable<String> given = Objects.requireNonNull(headings.get(section), () -> "no headings of " + section);
            Set<String> keys = StreamSupport.stream(given.spliterator(), false)
                    .map(SectionDictionary::key)
                    .collect(Collectors.toUnmodifiableSet());
            if (keys.isEmpty()) {
                throw new IllegalArgumentException("no headings of " + section);
            }
            normalized.put(section, keys);
        }
        this.headings = normalized;
    }

    CvFinding.Sections find(String text) {
        Set<String> lines = text.lines()
                .map(SectionDictionary::key)
                .filter(line -> !line.isEmpty() && line.split(" ").length <= MAX_WORDS)
                .collect(Collectors.toSet());
        List<CvSection> found = List.of(CvSection.values()).stream()
                .filter(section ->
                        headings.getOrDefault(section, Set.of()).stream().anyMatch(lines::contains))
                .toList();
        List<CvSection> missing = List.of(CvSection.values()).stream()
                .filter(section -> !found.contains(section))
                .toList();
        return new CvFinding.Sections(found, missing);
    }

    private static String key(String line) {
        return CvTerms.normalize(PUNCTUATION.matcher(line).replaceAll(" ")).replaceAll(" +", " ");
    }
}
