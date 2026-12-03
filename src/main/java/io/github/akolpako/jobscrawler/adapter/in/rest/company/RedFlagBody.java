package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import java.time.YearMonth;

public record RedFlagBody(String fact, String source, YearMonth date) {

    public static RedFlagBody from(Company.RedFlag flag) {
        return new RedFlagBody(flag.fact(), flag.source(), flag.date());
    }
}
