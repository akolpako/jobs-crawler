package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import org.jspecify.annotations.Nullable;

/** @param reason required: a block without a reason is refused */
record CompanyBlockRequest(@Nullable String reason) {}
