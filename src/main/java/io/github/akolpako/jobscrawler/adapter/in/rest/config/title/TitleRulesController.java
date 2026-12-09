package io.github.akolpako.jobscrawler.adapter.in.rest.config.title;

import io.github.akolpako.jobscrawler.adapter.in.rest.config.TitleRulesRequest;
import io.github.akolpako.jobscrawler.application.port.in.config.AuditTitleRulesUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The audit of the title rules on the stored titles; the rules themselves are saved with the settings. */
@RestController
@RequestMapping("/api/title-rules")
class TitleRulesController {

    private final AuditTitleRulesUseCase audit;

    TitleRulesController(AuditTitleRulesUseCase audit) {
        this.audit = audit;
    }

    @GetMapping("/audit")
    TitleAuditResponse audit() {
        return TitleAuditResponse.from(audit.audit());
    }

    /** What saving the rules of the body would do; nothing is saved. 400 on a word the rules refuse. */
    @PostMapping("/preview")
    TitleRulesChangeResponse preview(@RequestBody TitleRulesRequest body) {
        return TitleRulesChangeResponse.from(audit.preview(body.toDomain()));
    }
}
