package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;

/** A spelling still without a right answer, and what is wrong. */
record WrongPlaceBody(String key, String problem) {

    static WrongPlaceBody from(InvalidPart part) {
        return new WrongPlaceBody(part.id(), part.problem());
    }
}
