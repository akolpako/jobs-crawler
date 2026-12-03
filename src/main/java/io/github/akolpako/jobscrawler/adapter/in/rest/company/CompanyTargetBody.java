package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import org.jspecify.annotations.Nullable;

record CompanyTargetBody(@Nullable String city, @Nullable String careersUrl) {}
