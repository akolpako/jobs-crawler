package io.github.akolpako.jobscrawler.application.review;

import io.github.akolpako.jobscrawler.application.port.in.review.Review;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewList;
import io.github.akolpako.jobscrawler.application.port.in.review.ReviewUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.tracker.ApplicationTally;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.run.Run;
import java.util.List;
import java.util.Optional;

/**
 * Builds the review: the lists of the {@code new} vacancies, the possible duplicates, the vacancies rejected lately,
 * the last collections and the applications sent.
 */
public class ReviewService implements ReviewUseCase {

    private final ReviewLists lists;
    private final ApplicationTally applications;
    private final CriteriaRepository criteria;
    private final SourceConfigRepository sources;
    private final RunRepository runs;

    public ReviewService(
            ReviewLists lists,
            ApplicationTally applications,
            CriteriaRepository criteria,
            SourceConfigRepository sources,
            RunRepository runs) {
        this.lists = lists;
        this.applications = applications;
        this.criteria = criteria;
        this.sources = sources;
        this.runs = runs;
    }

    @Override
    public Review review() {
        List<ReviewList> built = lists.build();
        ApplicationTally.Count sent = applications.count();
        return new Review(
                criteria.findActive().map(CriteriaVersion::version).orElse(null),
                built,
                lists.duplicates(),
                lists.rejected(),
                lastCollects(),
                sent.thisMonth(),
                sent.total());
    }

    private List<Run> lastCollects() {
        return sources.findAll().stream()
                .map(SourceConfig::id)
                .map(runs::findLastAttempt)
                .flatMap(Optional::stream)
                .toList();
    }
}
