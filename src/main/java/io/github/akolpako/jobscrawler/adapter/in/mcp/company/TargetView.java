package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import org.jspecify.annotations.Nullable;

record TargetView(@Nullable String city, @Nullable String careersUrl) {

    static @Nullable TargetView from(Company.@Nullable Target target) {
        return target == null ? null : new TargetView(target.city(), target.careersUrl());
    }
}
