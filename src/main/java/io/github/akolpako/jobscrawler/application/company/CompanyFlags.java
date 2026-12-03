package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.SystemFlag;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** The system flags a vacancy gets from its company when it becomes {@code new}. */
final class CompanyFlags {

    private CompanyFlags() {}

    /** @param company {@code null} when the posting hides the employer, which gives no flags */
    static Set<SystemFlag> of(@Nullable Company company, ApplicationRepository applications, LocalDate today) {
        Set<SystemFlag> flags = EnumSet.noneOf(SystemFlag.class);
        if (company == null) {
            return flags;
        }
        String id = company.id();
        if (id != null && !applications.findByCompanyId(id).isEmpty()) {
            flags.add(SystemFlag.ALREADY_APPLIED);
        }
        if (company.reapplyWait(today)) {
            flags.add(SystemFlag.REAPPLY_WAIT);
        }
        return flags;
    }
}
