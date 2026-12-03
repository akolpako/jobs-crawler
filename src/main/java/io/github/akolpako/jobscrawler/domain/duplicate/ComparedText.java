package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.ArrayList;
import java.util.List;

/**
 * The words of a posting's text split into those compared and those on the lines our adapters append
 * ({@link PostingFacts}), each with its span in the text as stored.
 *
 * @param words   the compared words, in order
 * @param skipped the words of the adapters' lines, in order
 */
public record ComparedText(List<Word> words, List<Word> skipped) {

    public ComparedText {
        words = List.copyOf(words);
        skipped = List.copyOf(skipped);
    }

    public static ComparedText of(String text) {
        List<PostingFacts.Line> facts = PostingFacts.lines(text);
        List<Word> words = new ArrayList<>();
        List<Word> skipped = new ArrayList<>();
        for (Word word : TextWords.of(text)) {
            boolean fact = facts.stream().anyMatch(line -> line.holds(word.start()));
            (fact ? skipped : words).add(word);
        }
        return new ComparedText(words, skipped);
    }

    /** The keys of the compared words, in order. */
    public List<String> keys() {
        return words.stream().map(Word::key).toList();
    }
}
