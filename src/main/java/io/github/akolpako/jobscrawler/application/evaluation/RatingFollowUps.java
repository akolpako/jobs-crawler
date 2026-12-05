package io.github.akolpako.jobscrawler.application.evaluation;

import java.util.Objects;

/**
 * What the rating of a run writes besides the ratings.
 *
 * @param briefs       the briefs of the companies of a batch, before its ratings are submitted
 * @param translations the translations of the vacancies a batch rated, after its ratings are submitted
 */
record RatingFollowUps(BuiltInBriefs briefs, BuiltInTranslations translations) {

    RatingFollowUps {
        Objects.requireNonNull(briefs, "briefs");
        Objects.requireNonNull(translations, "translations");
    }
}
