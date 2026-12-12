package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Finding;

record FindingView(int n, String words) {

    static FindingView from(Finding found) {
        return new FindingView(found.n(), found.words());
    }
}
