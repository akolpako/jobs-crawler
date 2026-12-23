package io.github.akolpako.jobscrawler.domain.place;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What a spelling of the sites stands for. Only a resolved spelling gives its vacancies places. */
public sealed interface AliasState {

    /** The state without its data. */
    AliasKind kind();

    /** The places of the spelling; empty unless resolved. */
    default List<String> placeIds() {
        return List.of();
    }

    /**
     * Waits for a place: from the server when its directory leaves no doubt, otherwise from the agent.
     *
     * @param lease the batch of the agent it was handed to; {@code null} when no batch took it yet
     */
    record Pending(@Nullable SpellingLease lease) implements AliasState {

        /** Not handed to any batch. */
        public Pending() {
            this(null);
        }

        @Override
        public AliasKind kind() {
            return AliasKind.PENDING;
        }
    }

    /**
     * Stands for one place or several.
     *
     * @param placeIds one place, or several for a spelling naming several ({@code Bern, Luzern und Zürich}) */
    record Resolved(List<String> placeIds) implements AliasState {

        public Resolved {
            placeIds = List.copyOf(Objects.requireNonNull(placeIds, "placeIds").stream()
                    .distinct()
                    .toList());
            if (placeIds.isEmpty()) {
                throw new InvalidValueException(PlaceRefusal.RESOLVED_EMPTY.with());
            }
        }

        @Override
        public AliasKind kind() {
            return AliasKind.RESOLVED;
        }

        /** The spelling with place {@code from} replaced by {@code to}. */
        public Resolved replace(String from, String to) {
            return new Resolved(
                    placeIds.stream().map(id -> id.equals(from) ? to : id).toList());
        }
    }

    /** Means remote work. */
    record Remote() implements AliasState {
        @Override
        public AliasKind kind() {
            return AliasKind.REMOTE;
        }
    }

    /** The agent does not know where it is; waits for the user. */
    record Unsure() implements AliasState {
        @Override
        public AliasKind kind() {
            return AliasKind.UNSURE;
        }
    }

    /** The name is in several regions and the spelling does not say which; waits for the user. */
    record Ambiguous() implements AliasState {
        @Override
        public AliasKind kind() {
            return AliasKind.AMBIGUOUS;
        }
    }

    /**
     * Gets no place, by the user's decision: it names none ({@code Nice} cut out of {@code Nice to have}), or where it
     * is does not matter to the user. Its vacancies count as vacancies without a city wherever a place is judged.
     */
    record NoPlace() implements AliasState {
        @Override
        public AliasKind kind() {
            return AliasKind.NO_PLACE;
        }
    }

    /** The state of a spelling without its data, as stored and as queries select it. */
    enum AliasKind {
        PENDING,
        RESOLVED,
        REMOTE,
        UNSURE,
        AMBIGUOUS,
        NO_PLACE
    }
}
