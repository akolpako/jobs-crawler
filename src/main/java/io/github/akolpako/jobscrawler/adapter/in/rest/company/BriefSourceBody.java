package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import org.jspecify.annotations.Nullable;

/** @param title {@code null} when the search gave none */
record BriefSourceBody(String url, @Nullable String title) {

    static BriefSourceBody from(Company.WebPage page) {
        return new BriefSourceBody(page.url(), page.title());
    }
}
