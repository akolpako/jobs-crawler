package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import org.jspecify.annotations.Nullable;

record CompanyTargetRequest(@Nullable String city, @Nullable String careersUrl) {}
