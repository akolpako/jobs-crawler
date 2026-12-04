package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.Decision;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import org.jspecify.annotations.Nullable;

/**
 * @param status {@code shortlisted}, {@code rejected}, {@code applied}, {@code new} (a decision taken back) or
 *               {@code fetched}
 * @param reason the key of a reject reason ({@code GET /api/reject-reasons}); required for {@code rejected},
 *               ignored otherwise
 */
record VacancyStatusRequest(
        @KeysOf(values = {"shortlisted", "rejected", "applied", "new", "fetched"}) @Nullable
        String status,

        @Nullable String reason) {

    Decision toDecision() {
        String key = Requests.required(status, "status");
        return switch (ApiKeys.parse(VacancyStatus.class, key, "status")) {
            case SHORTLISTED -> new Decision.Shortlist();
            case REJECTED -> {
                String why = reason;
                if (why == null || why.isBlank()) {
                    throw new InvalidRequestException(RestRefusal.REJECTION_NEEDS_REASON.with());
                }
                yield new Decision.Reject(why.strip());
            }
            case APPLIED -> new Decision.Applied();
            case NEW -> new Decision.BackToReview();
            case FETCHED -> new Decision.ReturnToQueue();
            default -> throw new InvalidRequestException(RestRefusal.STATUS.with());
        };
    }
}
