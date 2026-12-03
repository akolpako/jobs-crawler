package io.github.akolpako.jobscrawler.adapter.in.mcp.review;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.ReasonInUse;

/** @param recent vacancies the user rejected for it in the last 30 days */
record ReasonView(String key, String label, int recent) {

    static ReasonView from(ReasonInUse use) {
        return new ReasonView(use.reason().key(), use.reason().label(), use.recent());
    }
}
