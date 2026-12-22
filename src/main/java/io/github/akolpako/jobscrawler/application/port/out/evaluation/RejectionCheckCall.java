package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import java.util.List;
import java.util.Objects;

/**
 * One call that checks the rejections of a filter answer, rule by rule.
 *
 * @param guide       how to check a claim
 * @param batch       the filter batch the claims are about; only its vacancies with a claim are sent
 * @param claims      at least one
 * @param corrections the earlier answers of this call and why each was not taken, oldest first
 */
public record RejectionCheckCall(
        ModelTarget target, String guide, Batch batch, List<RejectionClaim> claims, List<ModelCorrection> corrections) {

    public RejectionCheckCall {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(guide, "guide");
        Objects.requireNonNull(batch, "batch");
        claims = List.copyOf(claims);
        if (claims.isEmpty()) {
            throw new IllegalArgumentException("A check of rejections without a claim");
        }
        corrections = List.copyOf(corrections);
    }
}
