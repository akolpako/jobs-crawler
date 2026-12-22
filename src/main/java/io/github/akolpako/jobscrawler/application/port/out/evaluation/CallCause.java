package io.github.akolpako.jobscrawler.application.port.out.evaluation;

/** Why a batch was put to the model. */
public enum CallCause {
    /** The first call on the batch. */
    FIRST,
    /** The server asked the model to fix its last answer. */
    CORRECTION,
    /** The rejections of the filter's last answer are checked, or such a check is asked to be fixed. */
    REJECTION_CHECK,
    /** A brief found a recent red flag of a company, so the vacancies are rated again. */
    RED_FLAG
}
