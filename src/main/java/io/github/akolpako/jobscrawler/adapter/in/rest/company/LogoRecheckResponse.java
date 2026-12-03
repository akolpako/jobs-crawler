package io.github.akolpako.jobscrawler.adapter.in.rest.company;

import java.util.List;

/**
 * What a recheck of the refusals of sites did.
 *
 * @param listedAgain how many companies the logo agent finds in its list again
 * @param companies   their names
 */
record LogoRecheckResponse(int listedAgain, List<String> companies) {

    static LogoRecheckResponse of(List<String> companies) {
        return new LogoRecheckResponse(companies.size(), companies);
    }
}
