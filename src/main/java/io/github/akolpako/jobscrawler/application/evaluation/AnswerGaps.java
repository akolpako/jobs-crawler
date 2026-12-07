package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What an answer of the model leaves open on a batch: the vacancies whose part is not in shape and those it does not
 * answer at all. The model is told only about these; a run that gives up refuses each of them with its own reason.
 *
 * @param invalid the parts not in shape, one per vacancy
 * @param missing the vacancies of the batch the answer says nothing about
 */
record AnswerGaps(List<InvalidPart> invalid, List<String> missing) {

    AnswerGaps {
        invalid = List.copyOf(invalid);
        missing = List.copyOf(missing);
    }

    /** @param answered the vacancies the answer gives a part in shape for */
    static AnswerGaps of(Batch batch, Set<String> answered, List<InvalidPart> invalid) {
        Set<String> spoken = new HashSet<>(answered);
        invalid.forEach(part -> spoken.add(part.vacancyId()));
        List<String> missing = batch.vacancies().stream()
                .map(StageBatches::idOf)
                .filter(id -> !spoken.contains(id))
                .toList();
        List<InvalidPart> inBatch = invalid.stream()
                .filter(part -> !answered.contains(part.vacancyId()))
                .toList();
        return new AnswerGaps(inBatch, missing);
    }

    boolean none() {
        return invalid.isEmpty() && missing.isEmpty();
    }

    /**
     * What to tell the model.
     *
     * @param ask how to ask for the vacancies left out, followed by their ids
     * @return empty when nothing is open
     */
    Optional<String> problem(String ask) {
        List<String> lines =
                new ArrayList<>(invalid.stream().map(InvalidPart::problem).toList());
        if (!missing.isEmpty()) {
            lines.add(ask + missing);
        }
        return lines.isEmpty() ? Optional.empty() : Optional.of(String.join("\n", lines));
    }

    /** Why the run gives up on the vacancy: its own part's problem, or that the answer left it out. */
    String reasonFor(String vacancyId, String otherwise) {
        return invalid.stream()
                .filter(part -> part.vacancyId().equals(vacancyId))
                .map(InvalidPart::problem)
                .findFirst()
                .orElse(
                        missing.contains(vacancyId)
                                ? "Vacancy " + vacancyId + ": the answer gave nothing for it"
                                : otherwise);
    }
}
