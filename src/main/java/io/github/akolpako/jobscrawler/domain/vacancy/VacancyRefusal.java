package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of a vacancy, its translation and its preparation. */
public enum VacancyRefusal implements MessageKey {
    CV_TOO_MANY_GAPS,
    CV_TOO_MANY_LINES,
    CV_LINE_TOO_LONG,
    CV_BLANK_LINE,
    SOURCE_LANGUAGE,
    TRANSLATION_NOT_NEEDED,
    TRANSLATION_TOO_SHORT,
    QUOTE_NOT_FOUND,
    PLACE_IN_ALLOWED_COUNTRY,
    NOT_COMPANY_BLOCKED,
    WAITS_FOR_COMPANY,
    NOT_BACK_TO_REVIEW,
    SELF_DUPLICATE,
    NOT_LINKED,
    SELF_MERGE,
    IN_USER_WORK,
    NOT_EVALUATED_WITH_CRITERIA,
    FILTERED_WITH_OTHER_CRITERIA,
    NOT_JUDGED,
    UNEXPECTED_STATUS,
    ROLE_MISMATCH;

    @Override
    public String key() {
        return "vacancy." + name().toLowerCase(Locale.ROOT);
    }
}
