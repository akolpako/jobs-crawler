package io.github.akolpako.jobscrawler.domain.run;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** Why a run of the built-in evaluation or a call for CV advice ended; the first five end it ok, the rest failed. */
public enum StopReason {
    /** Nothing was left to evaluate. */
    DONE(RunStatus.OK, null),
    /** The run took as many vacancies per stage as its limit allows. */
    LIMIT_VACANCIES(RunStatus.OK, RunMark.LIMIT),
    /**
     * The run spent as much as its limit by money allows, or what is left of it pays for not one more vacancy of a
     * batch, not the whole company that comes next, or not a brief or translation the run needed.
     */
    LIMIT_COST(RunStatus.OK, RunMark.LIMIT),
    /** The user stopped the run. */
    STOPPED(RunStatus.OK, RunMark.STOPPED),
    /** The CV was replaced while the call for its advice went: the answer is not stored. */
    OUTDATED(RunStatus.OK, null),
    KEY_REJECTED(RunStatus.FAILED, null),
    BILLING(RunStatus.FAILED, null),
    REJECTED_REQUEST(RunStatus.FAILED, null),
    RATE_LIMITED(RunStatus.FAILED, null),
    UNAVAILABLE(RunStatus.FAILED, null),
    /** No model the run could use: none of the tier, or a model the user chose that the key may not use. */
    MODEL_UNAVAILABLE(RunStatus.FAILED, null),
    /** The server stopped while the run was going; the next start of the evaluation or of the server ends it. */
    INTERRUPTED(RunStatus.FAILED, null),
    /** A fault of the server. */
    FAULT(RunStatus.FAILED, null);

    private final RunStatus status;
    private final @Nullable RunMark mark;

    StopReason(RunStatus status, @Nullable RunMark mark) {
        this.status = status;
        this.mark = mark;
    }

    public RunStatus status() {
        return status;
    }

    /** The mark the run gets for it: {@link RunMark#LIMIT} for a limit, {@link RunMark#STOPPED} for a stop. */
    public Optional<RunMark> mark() {
        return Optional.ofNullable(mark);
    }
}
