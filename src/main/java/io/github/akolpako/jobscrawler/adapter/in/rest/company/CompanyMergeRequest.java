package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import org.jspecify.annotations.Nullable;

/** @param companyId the other record of the same company, which is merged in and removed */
record CompanyMergeRequest(@Nullable String companyId) {}
