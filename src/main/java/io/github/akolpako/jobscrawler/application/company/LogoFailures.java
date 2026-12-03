package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.company.LogoRefusedException;
import java.util.ArrayList;
import java.util.List;

/** What went wrong with the links of one attempt, in order; temporary only when every failure was. */
final class LogoFailures {

    private final List<Failure> failures = new ArrayList<>();

    void add(String link, LogoRefusedException e) {
        add(link + ": " + e.getMessage(), e.temporary());
    }

    void add(String reason, boolean temporary) {
        failures.add(new Failure(reason, temporary));
    }

    String reason() {
        return String.join("; ", failures.stream().map(Failure::reason).toList());
    }

    boolean temporary() {
        return !failures.isEmpty() && failures.stream().allMatch(Failure::temporary);
    }

    private record Failure(String reason, boolean temporary) {}
}
