package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvRedaction;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceChecks;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The call for the general recommendations: the answer goes back for a correction while the server refuses some of
 * it, at most {@link AdviceCall#MAX_CORRECTIONS} times; then the refused items are dropped. The result is stored only
 * while the CV is the one the call read.
 */
final class ReviewConversation {

    private final CvAdviceParts parts;
    private final CvAdviceStores stores;
    private final CvAdviceJournal journal;

    ReviewConversation(CvAdviceParts parts, CvAdviceStores stores, CvAdviceJournal journal) {
        this.parts = parts;
        this.stores = stores;
        this.journal = journal;
    }

    StopReason run(AdviceCall call) {
        String text = CvRedaction.redact(call.cv().extract().text());
        List<ModelCorrection> corrections = new ArrayList<>();
        while (true) {
            if (!corrections.isEmpty()) {
                call.logCorrection(corrections.size());
            }
            CvReviewReply reply = parts.model()
                    .review(new CvReviewCall(
                            call.target(),
                            parts.guides().review(),
                            text,
                            parts.checks().general(call.cv()),
                            call.language(),
                            corrections));
            call.meter().used(call.target(), reply.usage());
            boolean last = corrections.size() == AdviceCall.MAX_CORRECTIONS;
            switch (reply) {
                case CvReviewReply.Malformed malformed -> {
                    if (last) {
                        call.malformed(malformed.problem());
                        return StopReason.FAULT;
                    }
                    corrections.add(new ModelCorrection(malformed.answer(), malformed.problem()));
                }
                case CvReviewReply.Answered answered -> {
                    List<AdviceChecks.Problem> problems = AdviceChecks.ofReview(answered.recommendations(), text);
                    if (problems.isEmpty() || last) {
                        return save(call, call.kept(answered.recommendations(), problems));
                    }
                    corrections.add(AdviceCall.correction(answered.answer(), problems));
                }
            }
        }
    }

    private StopReason save(AdviceCall call, List<CvRecommendation> kept) {
        return OptimisticRetry.call(() -> {
            Optional<Cv> current = stores.records().find();
            if (current.isEmpty() || !current.get().cvId().equals(call.cv().cvId())) {
                return StopReason.OUTDATED;
            }
            CvReview review = new CvReview(
                    journal.now(), AdviceAuthor.BUILT_IN, call.target().model(), call.language(), call.runId(), kept);
            stores.records().save(current.get().withReview(review));
            return StopReason.DONE;
        });
    }
}
