package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The reasons to reject a vacancy, built from the active criteria. */
@RestController
class RejectReasonController {

    private final DecideUseCase decide;

    RejectReasonController(DecideUseCase decide) {
        this.decide = decide;
    }

    /**
     * The reasons in the order the UI numbers them: the most used in the last 30 days first, then the rest in the
     * order of the criteria, {@code other} last.
     */
    @GetMapping("/api/reject-reasons")
    List<RejectReasonBody> reasons() {
        return decide.rejectReasons().stream().map(RejectReasonBody::from).toList();
    }
}
