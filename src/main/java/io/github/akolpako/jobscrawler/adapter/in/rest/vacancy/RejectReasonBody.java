package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.ReasonInUse;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;

/**
 * @param key    a hard filter key, {@code minus_<n>} or {@code other}
 * @param recent vacancies rejected for it in the last 30 days
 */
record RejectReasonBody(String key, String label, int recent) {

    static RejectReasonBody from(ReasonInUse use) {
        RejectReason reason = use.reason();
        return new RejectReasonBody(reason.key(), reason.label(), use.recent());
    }
}
