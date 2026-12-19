package io.github.akolpako.jobscrawler.domain.cv;

import io.github.akolpako.jobscrawler.domain.shared.FunctionWords;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Tells the language of a CV by its function words, which every text has whatever its trade. */
public final class CvLanguage {

    /** Fewer hits than this say nothing. */
    private static final int MIN_HITS = 5;

    private CvLanguage() {}

    /** {@code en}, {@code de}, {@code fr} or {@code it}; {@code null} when the text says too little. */
    public static @Nullable String of(String text) {
        List<String> words = FunctionWords.words(text);
        return FunctionWords.BY_LANGUAGE.entrySet().stream()
                .map(entry -> Map.entry(entry.getKey(), FunctionWords.hits(words, entry.getValue())))
                .filter(entry -> entry.getValue() >= MIN_HITS)
                .max(Comparator.comparingLong(Map.Entry::getValue))
                .map(Map.Entry::getKey)
                .orElse(null);
    }
}
