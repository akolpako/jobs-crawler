package io.github.akolpako.jobscrawler.application.cv;

import java.util.Objects;

/** What a call in the background uses of its service. */
record CvAdviceWiring(CvAdviceParts parts, CvAdviceStores stores, CvAdviceJournal journal) {

    CvAdviceWiring {
        Objects.requireNonNull(parts, "parts");
        Objects.requireNonNull(stores, "stores");
        Objects.requireNonNull(journal, "journal");
    }
}
