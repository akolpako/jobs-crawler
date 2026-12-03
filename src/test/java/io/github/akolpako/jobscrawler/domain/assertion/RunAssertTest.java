package io.github.akolpako.jobscrawler.domain.assertion;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.run.Run;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RunAssertTest {

    private static final Instant FINISHED_AT = Instant.parse("2026-11-14T08:05:00Z");

    private final FakeRunRepository runs = new FakeRunRepository();

    @Test
    void hasSameStateAs_sameFields_passes() {
        Run run = RunFixture.collect().build();

        assertThatCode(() -> RunAssert.assertThat(run)
                        .hasSameStateAs(RunFixture.collect().build()))
                .doesNotThrowAnyException();
    }

    @Test
    void hasSameStateAs_otherStatus_fails() {
        Run run = RunFixture.collect().build();

        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> RunAssert.assertThat(run)
                        .hasSameStateAs(RunFixture.collect().succeeded().build()));
    }

    @Test
    void hasSameStateAs_otherVersion_fails() {
        Run stored = runs.insert(RunFixture.collect().build());
        Run saved = runs.update(stored);

        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> RunAssert.assertThat(saved).hasSameStateAs(stored));
    }

    @Test
    void hasSameStateExceptVersionAs_otherVersion_passes() {
        Run stored = runs.insert(RunFixture.collect().build());
        Run saved = runs.update(stored);

        assertThatCode(() -> RunAssert.assertThat(saved).hasSameStateExceptVersionAs(stored))
                .doesNotThrowAnyException();
    }

    @Test
    void hasSameStateExceptVersionAs_otherFinish_fails() {
        Run run = RunFixture.collect().succeededAt(FINISHED_AT).build();

        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> RunAssert.assertThat(run)
                        .hasSameStateExceptVersionAs(
                                RunFixture.collect().succeeded().build()));
    }

    @Test
    void hasFailedWith_failedWithOtherError_namesTheRun() {
        Run run = RunFixture.collect()
                .failedAt(FINISHED_AT, "jobs.ch answered 503")
                .build();

        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> RunAssert.assertThat(run).hasFailedWith("jobs.ch answered 429"))
                .withMessageContaining("errors of run null (COLLECT jobsch)");
    }
}
