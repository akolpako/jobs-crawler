package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import java.time.YearMonth;

public record RedFlagView(String fact, String source, YearMonth date) {

    public static RedFlagView from(Company.RedFlag flag) {
        return new RedFlagView(flag.fact(), flag.source(), flag.date());
    }
}
