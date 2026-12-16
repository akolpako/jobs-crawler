package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The model's own short texts and its marks, taken although they miss the form asked for: they only tell the user more
 * about a verdict, so a fault in one is not worth another call to the model and never costs the vacancy its verdict.
 */
final class AnswerWords {

    private static final Logger log = LoggerFactory.getLogger(AnswerWords.class);
    private static final Pattern SPACE = Pattern.compile("\\s+");
    private static final String CUT = "…";

    private AnswerWords() {}

    /**
     * What the vacancy shows for a rule, in one line and cut at a word when no chip holds it.
     *
     * @return {@code null} when the model gave none or a blank one: the UI then shows the name of the rule
     */
    static @Nullable String found(@Nullable String words) {
        return words == null || words.isBlank() ? null : cut(words, Finding.ACCEPTED_LENGTH);
    }

    /**
     * The marks of a verdict. A key that names no hard rule with {@code unclear} is dropped with a line in the log: a
     * mark changes neither the verdict nor the score, and the criteria have no question it could stand for.
     */
    static List<Criteria.Mark> marks(
            String vacancyId, @Nullable List<String> keys, @Nullable String other, Criteria criteria) {
        List<Criteria.Mark> marks = new ArrayList<>();
        for (String key : keys == null ? List.<String>of() : keys) {
            if (Criteria.OTHER.equals(key)) {
                continue;
            }
            if (criteria.hardRule(key).filter(Criteria.HardRule::marks).isPresent()) {
                marks.add(Criteria.Mark.of(key));
            } else {
                log.warn(
                        "The mark {} on vacancy {} is dropped: no hard rule with unclear has this key", key, vacancyId);
            }
        }
        if (other != null && !other.isBlank()) {
            marks.add(new Criteria.Mark(Criteria.OTHER, cut(other, Criteria.OTHER_ACCEPTED_LENGTH)));
        }
        return marks;
    }

    private static String cut(String words, int most) {
        String line = SPACE.matcher(words.strip()).replaceAll(" ");
        if (line.length() <= most) {
            return line;
        }
        String start = line.substring(0, most);
        int lastSpace = start.lastIndexOf(' ');
        return (lastSpace > 0 ? start.substring(0, lastSpace) : start.substring(0, most - 1)) + CUT;
    }
}
