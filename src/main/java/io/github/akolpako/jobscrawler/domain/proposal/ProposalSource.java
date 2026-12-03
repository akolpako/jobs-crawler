package io.github.akolpako.jobscrawler.domain.proposal;

/** The statistics a proposal is built on. */
public enum ProposalSource {
    /** Frequent reasons of the user's rejections. */
    REJECT_REASONS,
    /** Frequent texts of the agent's {@code other} marks. */
    OTHER_MARKS,
    /** The audit of the title rules. */
    TITLE_AUDIT
}
