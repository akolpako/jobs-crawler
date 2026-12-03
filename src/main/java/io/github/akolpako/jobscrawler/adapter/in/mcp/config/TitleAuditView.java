package io.github.akolpako.jobscrawler.adapter.in.mcp.config;

import io.github.akolpako.jobscrawler.domain.config.TitleAudit;
import java.util.List;

/** What the saved title rules do to the stored titles. */
record TitleAuditView(
        int titles,
        int passing,
        List<PassWordUseView> pass,
        List<FailWordUseView> fail,
        List<NearPassView> nearPasses) {

    static TitleAuditView from(TitleAudit audit) {
        return new TitleAuditView(
                audit.titles(),
                audit.passing(),
                audit.pass().stream().map(PassWordUseView::from).toList(),
                audit.fail().stream().map(FailWordUseView::from).toList(),
                audit.nearPasses().stream().map(NearPassView::from).toList());
    }
}
