package io.github.akolpako.jobscrawler.domain.model;

/** One kind of work a model does for the user; each has a model of its own. */
public enum AiTask {
    /** Judges the cards of new vacancies before their texts are downloaded. */
    CARD_CHECK,
    /** Checks the texts against the hard rules and recognises their places. */
    HARD_RULES,
    /** Puts the rejections of the hard rules to the model once more. */
    REJECTION_CHECK,
    /** Writes the short briefs of companies from a web search. */
    COMPANY_BRIEFS,
    RATING,
    TRANSLATION,
    /** Recommendations on the CV alone. */
    CV_REVIEW,
    /** Recommendations on the CV for one vacancy. */
    CV_FIT;

    /** Whether it works only with a model that searches the web. */
    public boolean needsWebSearch() {
        return this == COMPANY_BRIEFS;
    }
}
