package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class KeysOfSourcesTest {

    private static final String REST = "io.github.akolpako.jobscrawler.adapter.in.rest.";

    static Stream<Arguments> literalSets() {
        return Stream.of(
                Arguments.of("duplicate.DecisionBody", "rule", union(keys(PairRule.values()), ApiKeys.of(Actor.USER))),
                Arguments.of("pipeline.AttentionBody", "kind", subtypeKeys(Pipeline.Attention.class)),
                Arguments.of("config.SourceBody", "nextRunReason", subtypeKeys(NextRun.class)),
                Arguments.of("place.TownsBody", "state", subtypeKeys(TownFile.State.class)),
                Arguments.of("vacancy.LeaseBody", "step", keys(FilterResult.Step.values())),
                Arguments.of("vacancy.FilterBody", "step", keys(FilterResult.Step.values())),
                Arguments.of("tracker.EventRequest", "status", eventStatusKeys()),
                Arguments.of("tracker.ApplicationResponse", "nextStatuses", eventStatusKeys()),
                Arguments.of(
                        "proposal.DecisionRequest", "decision", keys(ProposalStatus.ACCEPTED, ProposalStatus.REJECTED)),
                Arguments.of(
                        "place.FoundBody",
                        "kind",
                        union(keys(PlaceKind.COUNTRY, PlaceKind.REGION, PlaceKind.CITY), "city_and_region")));
    }

    @ParameterizedTest(name = "{0}.{1}")
    @MethodSource("literalSets")
    void keysOf_literalSet_sameAsSource(String record, String component, Set<String> source) {
        Set<String> literal = literalKeys(record, component);

        assertThat(literal).isEqualTo(source);
    }

    @Test
    void keysOf_vacancyStatusRequest_statusesOfVacancy() {
        Set<String> literal = literalKeys("vacancy.VacancyStatusRequest", "status");

        assertThat(keys(VacancyStatus.values())).containsAll(literal);
    }

    private static Set<String> literalKeys(String record, String component) {
        RecordComponent found = Arrays.stream(recordClass(record).getRecordComponents())
                .filter(candidate -> candidate.getName().equals(component))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(record + " has no component " + component));
        KeysOf keys = Objects.requireNonNull(found.getAnnotation(KeysOf.class), record + "." + component);
        return Set.of(keys.values());
    }

    private static Class<?> recordClass(String record) {
        try {
            return Class.forName(REST + record);
        } catch (ClassNotFoundException e) {
            throw new IllegalArgumentException("No record " + record, e);
        }
    }

    private static Set<String> keys(Enum<?>... constants) {
        return Arrays.stream(constants).map(ApiKeys::of).collect(Collectors.toSet());
    }

    private static Set<String> eventStatusKeys() {
        return Arrays.stream(ApplicationStatus.values())
                .filter(status -> status != ApplicationStatus.APPLIED)
                .map(ApiKeys::of)
                .collect(Collectors.toSet());
    }

    private static Set<String> subtypeKeys(Class<?> sealed) {
        return Arrays.stream(sealed.getPermittedSubclasses())
                .map(type -> type.getSimpleName()
                        .replaceAll("([a-z])([A-Z])", "$1_$2")
                        .toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }

    private static Set<String> union(Set<String> keys, String more) {
        return Stream.concat(keys.stream(), Stream.of(more)).collect(Collectors.toSet());
    }
}
