package io.github.akolpako.jobscrawler.domain.duplicate;

import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceSide;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the rules of duplicates over pairs exported from a database, for calibrating them on real vacancies: the
 * signals and the verdict of each pair, and the verdict the rules of the key and Jaccard would give. Reads an
 * {@link Export} and writes a list of {@link Result}.
 */
final class PairsRun {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private PairsRun() {}

    static List<Result> run(Path export) {
        return run(JSON.readValue(export.toFile(), Export.class));
    }

    static void write(List<Result> results, Path to) {
        JSON.writerWithDefaultPrettyPrinter().writeValue(to.toFile(), results);
    }

    static List<Result> run(Export export) {
        PlaceTree tree =
                new PlaceTree(export.places().stream().map(PairsRun::place).toList(), List.of());
        PostingReader reader = new PostingReader(DuplicateWords.defaults());
        DuplicateRules rules = new DuplicateRules(export.threshold());
        return export.pairs().stream()
                .map(pair -> result(pair, reader, rules, tree, export.threshold()))
                .toList();
    }

    private static Result result(
            Pair pair, PostingReader reader, DuplicateRules rules, PlaceTree tree, double threshold) {
        boolean sameSite = pair.vacancy().site().equals(pair.candidate().site());
        CandidateStanding.Status status = status(pair.candidateStatus());
        CandidateStanding standing = sameSite
                ? CandidateStanding.sameSite(pair.candidateSeen(), status)
                : CandidateStanding.otherSite(status);
        PairSignals signals =
                PairSignals.between(posting(pair.vacancy(), reader), posting(pair.candidate(), reader), tree);
        PairDecision decision = rules.decide(signals, standing);
        return new Result(
                pair.vacancy().id(),
                pair.candidate().id(),
                name(decision.verdict()),
                name(decision.rule()),
                keyAndJaccard(pair, standing, threshold),
                Signals.of(signals));
    }

    private static CandidateStanding.Status status(String stored) {
        return switch (stored) {
            case "closed" -> CandidateStanding.Status.CLOSED;
            case "rejected" -> CandidateStanding.Status.REJECTED;
            default -> CandidateStanding.Status.OPEN;
        };
    }

    private static Posting posting(Side side, PostingReader reader) {
        return reader.read(side.role(), side.text(), PlaceSide.of(side.city(), spelling(side.spelling())));
    }

    private static @Nullable AliasState spelling(@Nullable Spelling spelling) {
        if (spelling == null) {
            return null;
        }
        return switch (spelling.state()) {
            case "pending" -> new AliasState.Pending();
            case "resolved" -> new AliasState.Resolved(spelling.placeIds());
            case "remote" -> new AliasState.Remote();
            case "unsure" -> new AliasState.Unsure();
            case "ambiguous" -> new AliasState.Ambiguous();
            default -> throw new IllegalArgumentException("unknown spelling state " + spelling.state());
        };
    }

    private static Place place(ExportedPlace place) {
        PlaceFixture fixture = switch (place.kind()) {
            case "country" -> PlaceFixture.country();
            case "region" -> PlaceFixture.region();
            case "city" -> PlaceFixture.city();
            case "district" -> PlaceFixture.district();
            default -> throw new IllegalArgumentException("unknown place kind " + place.kind());
        };
        return fixture.withId(place.id())
                .withName(place.name())
                .withCode(place.code())
                .withParentId(place.parentId())
                .build();
    }

    /** The verdict of the rules before containment: one key of title and city, Jaccard of 5 words. */
    private static String keyAndJaccard(Pair pair, CandidateStanding standing, double threshold) {
        boolean sameKey = DuplicateKey.title(pair.vacancy().role())
                        .equals(DuplicateKey.title(pair.candidate().role()))
                && DuplicateKey.city(pair.vacancy().city())
                        .equals(DuplicateKey.city(pair.candidate().city()));
        if (!sameKey) {
            return "none";
        }
        if (TextSimilarity.of(pair.vacancy().text(), pair.candidate().text()) < threshold) {
            return standing.sameSite() ? "none" : "doubtful";
        }
        boolean listed = !standing.closed() && (!standing.sameSite() || standing.seen());
        if (listed) {
            return standing.sameSite() ? "parallel" : "merged";
        }
        return standing.rejected() ? "merged_hidden" : "reposted";
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    /**
     * @param threshold the containment from which a pair is strong, {@code dedupThreshold}
     * @param places    the stored places, for the relation of the places of a pair
     */
    record Export(double threshold, List<ExportedPlace> places, List<Pair> pairs) {

        Export {
            places = List.copyOf(Objects.requireNonNullElse(places, List.of()));
            pairs = List.copyOf(pairs);
        }
    }

    /** @param kind {@code country}, {@code region}, {@code city} or {@code district} */
    record ExportedPlace(
            String id,
            String kind,
            String name,
            @Nullable String code,
            @Nullable String parentId) {}

    /**
     * @param vacancy         the vacancy whose text came later
     * @param candidate       the earlier vacancy, or the primary of its group
     * @param candidateSeen   a posting of the candidate on the site of {@code vacancy} was seen by the search of the
     *                        run that found it
     * @param candidateStatus the status of the candidate, as stored ({@code new}, {@code closed}…)
     */
    record Pair(Side vacancy, Side candidate, boolean candidateSeen, String candidateStatus) {}

    /**
     * @param site     the source, {@code jobsch}, {@code linkedin} or {@code swissdevjobs}
     * @param city     {@code null} when the site gave none
     * @param spelling the stored spelling of {@code city}; {@code null} when it is not stored
     */
    record Side(
            String id,
            String site,
            String role,
            String text,
            @Nullable String city,
            @Nullable Spelling spelling) {}

    /** @param state {@code pending}, {@code resolved}, {@code remote}, {@code unsure} or {@code ambiguous} */
    record Spelling(String state, List<String> placeIds) {

        Spelling {
            placeIds = List.copyOf(Objects.requireNonNullElse(placeIds, List.of()));
        }
    }

    /** @param keyAndJaccard the verdict of the rules of one key and Jaccard over 5 words */
    record Result(
            String vacancyId, String candidateId, String verdict, String rule, String keyAndJaccard, Signals signals) {}

    record Signals(
            double containment,
            double jaccard,
            double lengthRatio,
            List<Integer> words,
            String title,
            boolean levelConflict,
            String place,
            String reference) {

        static Signals of(PairSignals signals) {
            TextOverlap text = signals.text();
            return new Signals(
                    text.containment(),
                    text.jaccard(),
                    text.lengthRatio(),
                    List.of(text.words(), text.otherWords()),
                    name(signals.title()),
                    signals.levelConflict(),
                    name(signals.place()),
                    name(signals.reference()));
        }
    }
}
