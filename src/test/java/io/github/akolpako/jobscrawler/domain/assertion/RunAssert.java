package io.github.akolpako.jobscrawler.domain.assertion;

import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import java.time.Instant;
import org.assertj.core.api.AbstractObjectAssert;
import org.assertj.core.api.Assertions;
import org.assertj.core.api.InstanceOfAssertFactory;
import org.jspecify.annotations.Nullable;

public final class RunAssert extends AbstractObjectAssert<RunAssert, Run> {

    /** For {@code get(RunAssert.RUN)} on an Optional. */
    public static final InstanceOfAssertFactory<Run, RunAssert> RUN =
            new InstanceOfAssertFactory<>(Run.class, RunAssert::assertThat);

    private RunAssert(Run actual) {
        super(actual, RunAssert.class);
    }

    public static RunAssert assertThat(Run actual) {
        return new RunAssert(actual);
    }

    public RunAssert hasStage(RunStage expected) {
        isNotNull();
        Assertions.assertThat(actual.stage()).as("stage of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} for a stage that is not tied to one source */
    public RunAssert hasSource(@Nullable String expected) {
        isNotNull();
        Assertions.assertThat(actual.source()).as("source of %s", subject()).isEqualTo(expected);
        return this;
    }

    public RunAssert hasStatus(RunStatus expected) {

        isNotNull();
        Assertions.assertThat(actual.status()).as("status of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** Succeeded without a single error. */
    public RunAssert isOk() {
        hasStatus(RunStatus.OK);
        return hasErrors();
    }

    /** Failed, and its errors are exactly these, in this order. */
    public RunAssert hasFailedWith(String... errors) {
        hasStatus(RunStatus.FAILED);
        return hasErrors(errors);
    }

    /** Exactly these errors, in this order; none when called without arguments. */
    public RunAssert hasErrors(String... expected) {
        isNotNull();
        Assertions.assertThat(actual.errors()).as("errors of %s", subject()).containsExactly(expected);
        return this;
    }

    /** Exactly these marks; none when called without arguments. */
    public RunAssert hasMarks(RunMark... expected) {
        isNotNull();
        Assertions.assertThat(actual.marks()).as("marks of %s", subject()).containsExactlyInAnyOrder(expected);
        return this;
    }

    public RunAssert hasCounters(RunCounters expected) {
        isNotNull();
        Assertions.assertThat(actual.counters()).as("counters of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} while the run is running */
    public RunAssert hasFinishedAt(@Nullable Instant expected) {
        isNotNull();
        Assertions.assertThat(actual.finishedAt().orElse(null))
                .as("finishedAt of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} when the run was not blocked or the refusal was not recorded */
    public RunAssert hasRefusal(@Nullable RunRefusal expected) {
        isNotNull();
        Assertions.assertThat(actual.refusal()).as("refusal of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} when the run was not blocked or the site named no {@code Retry-After} */
    public RunAssert hasRetryAfter(@Nullable Instant expected) {
        isNotNull();
        Assertions.assertThat(actual.retryAfter())
                .as("retryAfter of %s", subject())
                .isEqualTo(expected);
        return this;
    }

    /** @param expected {@code null} when the agent named no model */
    public RunAssert hasModel(@Nullable String expected) {
        isNotNull();
        Assertions.assertThat(actual.model()).as("model of %s", subject()).isEqualTo(expected);
        return this;
    }

    /** Every field equal, the id and the version included; a state or an evaluation of another type differs. */
    public RunAssert hasSameStateAs(Run expected) {
        isNotNull();
        Assertions.assertThat(actual)
                .as(subject())
                .usingRecursiveComparison()
                .withStrictTypeChecking()
                .isEqualTo(expected);
        return this;
    }

    /** Every field equal except the version, which a save bumps. */
    public RunAssert hasSameStateExceptVersionAs(Run expected) {
        isNotNull();
        Assertions.assertThat(actual)
                .as(subject())
                .usingRecursiveComparison()
                .ignoringFields("version")
                .isEqualTo(expected);
        return this;
    }

    private String subject() {
        String self = "run " + actual.id() + " (" + actual.stage() + " " + actual.source() + ")";
        return descriptionText().isEmpty() ? self : self + " (" + descriptionText() + ")";
    }
}
