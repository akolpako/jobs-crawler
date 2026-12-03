package io.github.akolpako.jobscrawler.domain.duplicate;

/**
 * One word of a text, as the comparison sees it, and where it stands in the text as written.
 *
 * @param key   the word in lower case without accents
 * @param start the index of its first character in the original text
 * @param end   the index after its last character in the original text
 */
public record Word(String key, int start, int end) {

    public Word {
        if (key.isEmpty() || start < 0 || end <= start) {
            throw new IllegalArgumentException("a word has a key and a span, not " + key + " " + start + "-" + end);
        }
    }
}
