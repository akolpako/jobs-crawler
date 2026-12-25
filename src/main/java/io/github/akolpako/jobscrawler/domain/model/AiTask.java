package io.github.akolpako.jobscrawler.domain.model;

import java.util.List;

/** One kind of work a model does for the user; each has a model of its own. */
public enum AiTask {
    /** Judges the cards of new vacancies before their texts are downloaded. */
    CARD_CHECK(AiStage.COLLECT, true, SentData.CARDS, SentData.HARD_RULES, SentData.NOTES),
    /** Checks the texts against the hard rules and recognises their places. */
    HARD_RULES(AiStage.EVALUATE, false, SentData.VACANCY_TEXTS, SentData.CRITERIA),
    /** Puts the rejections of the hard rules to the model once more. */
    REJECTION_CHECK(AiStage.EVALUATE, true, SentData.REJECTED_VACANCIES, SentData.HARD_RULES),
    /** Writes the short briefs of companies from a web search. */
    COMPANY_BRIEFS(AiStage.EVALUATE, true, SentData.COMPANIES),
    RATING(AiStage.EVALUATE, false, SentData.VACANCY_TEXTS, SentData.CRITERIA, SentData.BRIEFS),
    TRANSLATION(AiStage.EVALUATE, true, SentData.VACANCY_TEXTS),
    /** Recommendations on the CV alone. */
    CV_REVIEW(AiStage.PREPARE, true, SentData.CV_TEXT, SentData.CV_FINDINGS),
    /** Recommendations on the CV for one vacancy. */
    CV_FIT(AiStage.PREPARE, true, SentData.CV_TEXT, SentData.CV_FINDINGS, SentData.VACANCY_TEXTS);

    private final AiStage stage;
    private final boolean optional;
    private final List<SentData> sends;

    AiTask(AiStage stage, boolean optional, SentData... sends) {
        this.stage = stage;
        this.optional = optional;
        this.sends = List.of(sends);
    }

    public AiStage stage() {
        return stage;
    }

    /** Whether its stage works without it, so that the user may switch it off. */
    public boolean optional() {
        return optional;
    }

    public List<SentData> sends() {
        return sends;
    }

    /** Whether it works only with a model that searches the web. */
    public boolean needsWebSearch() {
        return this == COMPANY_BRIEFS;
    }
}
