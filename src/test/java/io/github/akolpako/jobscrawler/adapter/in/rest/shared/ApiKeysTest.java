package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationReminder;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationSegment;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.util.Arrays;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ApiKeysTest {

    static Stream<Arguments> enumsWithOwnKeys() {
        return Stream.of(
                        keys(ApplicationStatus.values(), ApplicationStatus::key),
                        keys(ApplicationSegment.values(), ApplicationSegment::key),
                        keys(ApplicationReminder.values(), ApplicationReminder::key),
                        keys(Band.values(), Band::key),
                        keys(ArchiveScope.values(), ArchiveScope::key))
                .flatMap(Function.identity());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("enumsWithOwnKeys")
    void of_enumWithOwnKey_sameKey(Enum<?> constant, String ownKey) {
        String key = ApiKeys.of(constant);

        assertThat(key).isEqualTo(ownKey);
    }

    private static <E extends Enum<E>> Stream<Arguments> keys(E[] constants, Function<E, String> key) {
        return Arrays.stream(constants).map(constant -> Arguments.of(constant, key.apply(constant)));
    }
}
