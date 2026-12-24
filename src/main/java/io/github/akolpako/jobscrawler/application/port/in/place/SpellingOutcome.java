package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import java.util.Objects;

/** What became of the agent's answer on a spelling. An answer refused leaves the spelling waiting. */
public sealed interface SpellingOutcome {

    String key();

    /** The spelling is marked; its vacancies have its places. */
    record Marked(PlaceAlias spelling) implements SpellingOutcome {

        public Marked {
            Objects.requireNonNull(spelling, "spelling");
        }

        @Override
        public String key() {
            return spelling.key();
        }
    }

    /**
     * The answer was dropped.
     *
     * @param reason what was wrong, for the agent
     */
    record Refused(String key, String reason) implements SpellingOutcome {

        public Refused {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(reason, "reason");
        }
    }

    /**
     * The answer was dropped whatever it says: the batch does not hold the spelling, which still waits, since its
     * lease ran out or it is of another batch.
     */
    record NotHeld(String key) implements SpellingOutcome {

        public NotHeld {
            Objects.requireNonNull(key, "key");
        }
    }

    /**
     * The answer was dropped: the spelling has the answer of an agent stored already, from an earlier call or another
     * batch. Nothing more is needed for it.
     */
    record AlreadyAnswered(String key) implements SpellingOutcome {

        public AlreadyAnswered {
            Objects.requireNonNull(key, "key");
        }
    }
}
