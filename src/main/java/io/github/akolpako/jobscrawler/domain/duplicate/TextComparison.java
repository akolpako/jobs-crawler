package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Two texts side by side as the check for duplicates compares them, each cut into chunks of words: in common, its own
 * and skipped. A word is in common when it stands in a shingle of {@value TextOverlap#SHINGLE} words the other text
 * has, the same shingles that give the containment, so a page marks the texts without a second algorithm.
 *
 * @param chunks      the chunks of the first text, in order
 * @param otherChunks the chunks of the second text, in order
 */
public record TextComparison(List<TextChunk> chunks, List<TextChunk> otherChunks, TextOverlap overlap) {

    public TextComparison {
        chunks = List.copyOf(chunks);
        otherChunks = List.copyOf(otherChunks);
        Objects.requireNonNull(overlap, "overlap");
    }

    public static TextComparison of(String text, String otherText) {
        ComparedText one = ComparedText.of(text);
        ComparedText other = ComparedText.of(otherText);
        return new TextComparison(chunks(one, other), chunks(other, one), TextOverlap.of(one, other));
    }

    private static List<TextChunk> chunks(ComparedText text, ComparedText other) {
        boolean[] common = common(text.keys(), TextSimilarity.shingles(other.keys(), TextOverlap.SHINGLE));
        List<Marked> marked = new ArrayList<>();
        for (int i = 0; i < text.words().size(); i++) {
            marked.add(new Marked(text.words().get(i), common[i] ? TextChunk.Kind.COMMON : TextChunk.Kind.OWN));
        }
        text.skipped().forEach(word -> marked.add(new Marked(word, TextChunk.Kind.SKIPPED)));
        return join(marked.stream()
                .sorted(Comparator.comparingInt(word -> word.word().start())));
    }

    private static boolean[] common(List<String> keys, Set<String> otherShingles) {
        boolean[] common = new boolean[keys.size()];
        if (keys.isEmpty()) {
            return common;
        }
        if (keys.size() < TextOverlap.SHINGLE) {
            Arrays.fill(common, otherShingles.contains(String.join(" ", keys)));
            return common;
        }
        for (int i = 0; i + TextOverlap.SHINGLE <= keys.size(); i++) {
            if (otherShingles.contains(String.join(" ", keys.subList(i, i + TextOverlap.SHINGLE)))) {
                Arrays.fill(common, i, i + TextOverlap.SHINGLE, true);
            }
        }
        return common;
    }

    private static List<TextChunk> join(Stream<Marked> words) {
        List<TextChunk> chunks = new ArrayList<>();
        words.forEach(marked -> {
            TextChunk last = chunks.isEmpty() ? null : chunks.getLast();
            if (last != null && last.kind() == marked.kind()) {
                chunks.set(
                        chunks.size() - 1,
                        new TextChunk(last.start(), marked.word().end(), last.kind()));
                return;
            }
            chunks.add(new TextChunk(marked.word().start(), marked.word().end(), marked.kind()));
        });
        return chunks;
    }

    private record Marked(Word word, TextChunk.Kind kind) {}
}
