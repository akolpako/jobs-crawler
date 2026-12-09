package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.CvGuideKind;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.application.port.in.cv.WriteCvAdviceUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceChecks;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatusName;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Stores what the agent recommends on the CV after the checks of {@link AdviceChecks}. The agent reads the CV as
 * uploaded, without the labels the server's own call puts in place of contacts, so its quotes are checked against
 * that text and the whole text of the vacancy.
 */
public class CvAgentAdviceService implements WriteCvAdviceUseCase {

    static final int MAX_MODEL = 100;

    private final CvAdviceStores stores;
    private final CvGuides guides;
    private final Clock clock;

    public CvAgentAdviceService(CvAdviceStores stores, CvGuides guides, Clock clock) {
        this.stores = stores;
        this.guides = guides;
        this.clock = clock;
    }

    @Override
    public MainLanguage mainLanguage() {
        return stores.language();
    }

    @Override
    public String guide(CvGuideKind kind) {
        return switch (kind) {
            case REVIEW -> guides.review();
            case FIT -> guides.fit();
        };
    }

    @Override
    public CvReview submitReview(String model, List<CvRecommendation> recommendations) {
        refuseModel(model);
        return OptimisticRetry.call(() -> {
            Cv cv = readableCv();
            refuse(AdviceChecks.ofReview(recommendations, cv.extract().text()));
            CvReview review =
                    new CvReview(clock.instant(), AdviceAuthor.AGENT, model, stores.language(), null, recommendations);
            stores.records().save(cv.withReview(review));
            return review;
        });
    }

    @Override
    public CvFitAdvice submitFit(
            String vacancyId, String model, List<FitKeyword> keywords, List<FitRecommendation> recommendations) {
        Vacancy vacancy =
                stores.vacancies().findById(vacancyId).orElseThrow(() -> new UnknownVacancyException(vacancyId));
        if (!CvAdviceService.PREPARE.contains(vacancy.status())) {
            throw new IllegalTransitionException(CvRefusal.FIT_STATUS.with(VacancyStatusName.of(vacancy.status())));
        }
        refuseModel(model);
        Cv cv = readableCv();
        String quotable = vacancy.role() + "\n" + Objects.requireNonNullElse(vacancy.text(), "");
        refuse(AdviceChecks.ofFit(keywords, recommendations, cv.extract().text(), quotable));
        CvFitAdvice advice = new CvFitAdvice(
                vacancyId,
                cv.cvId(),
                clock.instant(),
                AdviceAuthor.AGENT,
                model,
                stores.language(),
                null,
                keywords,
                recommendations,
                null);
        return OptimisticRetry.call(() -> {
            if (!readableCv().cvId().equals(advice.cvId())) {
                throw new InvalidValueException(CvRefusal.CHANGED.with());
            }
            Long stored =
                    stores.fits().find(vacancyId).map(CvFitAdvice::version).orElse(null);
            return stores.fits().save(advice.withVersion(stored));
        });
    }

    private Cv readableCv() {
        Cv cv = stores.records().find().orElseThrow(CvMissingException::new);
        if (!cv.hasText()) {
            throw new InvalidValueException(CvRefusal.NO_TEXT.with());
        }
        return cv;
    }

    private static void refuseModel(String model) {
        if (model.isBlank() || model.length() > MAX_MODEL) {
            throw new InvalidValueException(CvRefusal.MODEL_NAME.with(MAX_MODEL));
        }
    }

    private static void refuse(List<AdviceChecks.Problem> problems) {
        if (problems.isEmpty()) {
            return;
        }
        throw new InvalidValueException(CvRefusal.ADVICE_REFUSED.with(
                problems.stream().map(AdviceChecks.Problem::correction).collect(Collectors.joining("; "))));
    }
}
