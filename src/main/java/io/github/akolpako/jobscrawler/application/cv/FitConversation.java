package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitReply;
import io.github.akolpako.jobscrawler.application.port.out.cv.FitVacancy;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvRedaction;
import io.github.akolpako.jobscrawler.domain.cv.CvVacancy;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceChecks;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The call for the recommendations for one vacancy, corrected and stored as {@link ReviewConversation} does; the
 * text of the vacancy is cut as the text of the CV is.
 */
final class FitConversation {

    private final CvAdviceParts parts;
    private final CvAdviceStores stores;
    private final CvAdviceJournal journal;

    FitConversation(CvAdviceParts parts, CvAdviceStores stores, CvAdviceJournal journal) {
        this.parts = parts;
        this.stores = stores;
        this.journal = journal;
    }

    StopReason run(AdviceCall call, Vacancy vacancy) {
        String cvText = CvRedaction.redact(call.cv().extract().text());
        String vacancyText = CvRedaction.shortened(Objects.requireNonNullElse(vacancy.text(), ""));
        String quotable = vacancy.role() + "\n" + vacancyText;
        FitVacancy read = new FitVacancy(vacancy.role(), vacancy.company(), vacancy.city(), vacancyText);
        Translation translation = vacancy.translation();
        CvVacancy checked = new CvVacancy(
                vacancy.role(), vacancy.text(), translation == null ? null : translation.sourceLanguage());
        List<ModelCorrection> corrections = new ArrayList<>();
        while (true) {
            if (!corrections.isEmpty()) {
                call.logCorrection(corrections.size());
            }
            CvFitReply reply = parts.model()
                    .fit(new CvFitCall(
                            call.target(),
                            parts.guides().fit(),
                            cvText,
                            read,
                            parts.checks().forVacancy(call.cv().extract(), checked),
                            call.language(),
                            corrections));
            call.meter().used(call.target(), reply.usage());
            boolean last = corrections.size() == AdviceCall.MAX_CORRECTIONS;
            switch (reply) {
                case CvFitReply.Malformed malformed -> {
                    if (last) {
                        call.malformed(malformed.problem());
                        return StopReason.FAULT;
                    }
                    corrections.add(new ModelCorrection(malformed.answer(), malformed.problem()));
                }
                case CvFitReply.Answered answered -> {
                    List<AdviceChecks.Problem> problems =
                            AdviceChecks.ofFit(answered.keywords(), answered.recommendations(), cvText, quotable);
                    if (problems.isEmpty() || last) {
                        return save(call, vacancy, answered, problems);
                    }
                    corrections.add(AdviceCall.correction(answered.answer(), problems));
                }
            }
        }
    }

    private StopReason save(
            AdviceCall call, Vacancy vacancy, CvFitReply.Answered answered, List<AdviceChecks.Problem> problems) {
        List<AdviceChecks.Problem> ofKeywords = problems.stream()
                .filter(problem -> problem.item().startsWith("keyword"))
                .toList();
        List<AdviceChecks.Problem> ofRecommendations = problems.stream()
                .filter(problem -> !ofKeywords.contains(problem))
                .toList();
        String vacancyId = Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
        CvFitAdvice advice = new CvFitAdvice(
                vacancyId,
                call.cv().cvId(),
                journal.now(),
                AdviceAuthor.BUILT_IN,
                call.target().model(),
                call.language(),
                call.runId(),
                call.kept(answered.keywords(), ofKeywords),
                call.kept(answered.recommendations(), ofRecommendations),
                null);
        return OptimisticRetry.call(() -> {
            Optional<Cv> current = stores.records().find();
            if (current.isEmpty() || !current.get().cvId().equals(call.cv().cvId())) {
                return StopReason.OUTDATED;
            }
            Long stored =
                    stores.fits().find(vacancyId).map(CvFitAdvice::version).orElse(null);
            stores.fits().save(advice.withVersion(stored));
            return StopReason.DONE;
        });
    }
}
