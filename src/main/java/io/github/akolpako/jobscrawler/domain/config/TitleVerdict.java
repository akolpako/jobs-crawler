package io.github.akolpako.jobscrawler.domain.config;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Result of {@link TitleRules#check(String)}: every rule word of each list found in the title, as the rules spell it,
 * in the order of the list.
 */
public record TitleVerdict(List<String> passWords, List<String> failWords, List<String> overrideWords) {

    public TitleVerdict {
        passWords = List.copyOf(passWords);
        failWords = List.copyOf(failWords);
        overrideWords = List.copyOf(overrideWords);
    }

    public boolean passed() {
        return !passWords.isEmpty() && (failWords.isEmpty() || !overrideWords.isEmpty());
    }

    /** The first fail word found, the one a rejection is stored with; {@code null} when the title has none. */
    public @Nullable String failWord() {
        return failWords.isEmpty() ? null : failWords.getFirst();
    }

    /**
     * Whether the fail words alone reject the title: it has a pass word, a fail word and no override, so it would pass
     * without its fail words.
     */
    public boolean nearPass() {
        return !passWords.isEmpty() && !failWords.isEmpty() && overrideWords.isEmpty();
    }
}
