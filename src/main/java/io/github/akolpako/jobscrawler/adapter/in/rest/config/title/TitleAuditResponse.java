package io.github.akolpako.jobscrawler.adapter.in.rest.config.title;

import io.github.akolpako.jobscrawler.domain.config.TitleAudit;
import java.util.List;

/** What the saved title rules do to the stored titles. */
record TitleAuditResponse(
        int titles,
        int passing,
        List<PassWordUseResponse> pass,
        List<FailWordUseResponse> fail,
        List<NearPassResponse> nearPasses) {

    static TitleAuditResponse from(TitleAudit audit) {
        return new TitleAuditResponse(
                audit.titles(),
                audit.passing(),
                audit.pass().stream().map(PassWordUseResponse::from).toList(),
                audit.fail().stream().map(FailWordUseResponse::from).toList(),
                audit.nearPasses().stream().map(NearPassResponse::from).toList());
    }
}
