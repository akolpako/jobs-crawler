package io.github.akolpako.jobscrawler.domain.config;

import java.util.List;
import java.util.Objects;

/** A title dropped only by its fail words: it has a pass word and no override. */
public record NearPass(String id, String title, List<String> passWords, List<String> failWords) {

    public NearPass {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        passWords = List.copyOf(passWords);
        failWords = List.copyOf(failWords);
    }
}
