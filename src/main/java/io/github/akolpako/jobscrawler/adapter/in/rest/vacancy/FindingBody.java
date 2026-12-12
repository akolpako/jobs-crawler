package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Finding;

/** @param words what the vacancy text shows for the plus or minus with the number {@code n}, in the rater's words */
record FindingBody(int n, String words) {

    static FindingBody from(Finding found) {
        return new FindingBody(found.n(), found.words());
    }
}
