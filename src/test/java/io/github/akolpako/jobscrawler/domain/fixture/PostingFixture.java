package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.duplicate.Posting;
import io.github.akolpako.jobscrawler.domain.duplicate.PostingReader;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.PlaceSide;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy as the check for duplicates reads it with the default words: {@code Senior Java Engineer} in Zürich
 * ({@link PlaceFixture#ZURICH}, resolved) with the text {@code words(1, 200)}.
 */
public final class PostingFixture {

    private String role = "Senior Java Engineer";
    private String text = words(1, 200);
    private @Nullable String city = "Zürich";
    private @Nullable AliasState spelling = new AliasState.Resolved(List.of(PlaceFixture.ZURICH));

    private PostingFixture() {}

    public static PostingFixture create() {
        return new PostingFixture();
    }

    /**
     * A text of distinct words {@code w<from>} to {@code w<to>}, so that the shingles two texts share can be
     * counted: {@code to - from - 1} shingles of 3 words.
     */
    public static String words(int from, int to) {
        return IntStream.rangeClosed(from, to).mapToObj(n -> "w" + n).collect(Collectors.joining(" "));
    }

    public PostingFixture withRole(String role) {
        this.role = role;
        return this;
    }

    public PostingFixture withText(String text) {
        this.text = text;
        return this;
    }

    /** In {@code city}, its spelling resolved to {@code placeIds}. */
    public PostingFixture resolvedIn(String city, String... placeIds) {
        return spelledIn(city, new AliasState.Resolved(List.of(placeIds)));
    }

    /** In {@code city}, its spelling waiting for the agent. */
    public PostingFixture pendingIn(String city) {
        return spelledIn(city, new AliasState.Pending());
    }

    /** In {@code city}, its spelling in {@code spelling}; {@code null} for no city or a spelling not stored. */
    public PostingFixture spelledIn(@Nullable String city, @Nullable AliasState spelling) {
        this.city = city;
        this.spelling = spelling;
        return this;
    }

    public Posting build() {
        return new PostingReader(DuplicateWords.defaults()).read(role, text, PlaceSide.of(city, spelling));
    }
}
