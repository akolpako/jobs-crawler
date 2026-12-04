package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyEdit;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The fields the user sets. Absent {@code blocked} and {@code target} mean none, absent {@code watch} not watched; {@code version}
 * is required to change a stored company and ignored when adding one.
 */
record CompanyRequest(
        @Nullable String name,
        @Nullable List<String> aliases,
        @Nullable CompanyBlockRequest blocked,
        @Nullable Boolean watch,
        @Nullable CompanyTargetRequest target,
        @Nullable Long version) {

    CompanyEdit toEdit() {
        String named = Requests.required(name, "name");
        List<String> also = aliases == null ? List.of() : aliases;
        CompanyBlockRequest block = blocked;
        CompanyTargetRequest targeted = target;
        return Requests.build(
                RestRefusal.INVALID_COMPANY,
                () -> new CompanyEdit(
                        named.strip(),
                        also.stream().map(String::strip).toList(),
                        block == null ? null : new Company.Block(Requests.required(block.reason(), "blocked.reason")),
                        Boolean.TRUE.equals(watch),
                        targeted == null ? null : new Company.Target(targeted.city(), targeted.careersUrl())));
    }
}
