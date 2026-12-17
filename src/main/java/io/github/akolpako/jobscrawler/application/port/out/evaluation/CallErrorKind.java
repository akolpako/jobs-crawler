package io.github.akolpako.jobscrawler.application.port.out.evaluation;

/** Why a vacancy of a call was not taken; each is a reason to ask again. */
public enum CallErrorKind {
    /** Nothing of the answer could be read. */
    WHOLE_ANSWER,
    /** The part on the vacancy is not in the shape asked for. */
    PART_SHAPE,
    /** The server refused the part on the vacancy. */
    SERVER_REFUSED,
    /** The answer gave nothing on the vacancy; a call lists them in {@link CallOutcome#missing()}. */
    MISSING,
    /** The answer named a vacancy not of the batch; a call lists them in {@link CallOutcome#foreign()}. */
    FOREIGN,
    /** An answer on a place is wrong; a call lists them in {@link PlacesOutcome#wrong()}. */
    PLACES,
    /** A brief found a recent red flag of the company, so the vacancy is rated again. */
    RED_FLAG
}
