package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.collect.CollectJournal;
import io.github.akolpako.jobscrawler.application.cv.CvAdviceJournal;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInJournal;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.EvaluateLock;
import java.util.Objects;

/**
 * The locks an import of a full archive holds, so that neither a collection nor a run of the built-in evaluation
 * writes into the collections it replaces, and the journals of the runs it ends. The calls for CV advice need no
 * lock: the collections they write are not in the archive, and their records in it came from another database.
 */
public record ImportLocks(
        CollectLock collect,
        CollectJournal collectJournal,
        EvaluateLock evaluate,
        BuiltInJournal evaluateJournal,
        CvAdviceJournal cvAdviceJournal) {

    public ImportLocks {
        Objects.requireNonNull(collect, "collect");
        Objects.requireNonNull(collectJournal, "collectJournal");
        Objects.requireNonNull(evaluate, "evaluate");
        Objects.requireNonNull(evaluateJournal, "evaluateJournal");
        Objects.requireNonNull(cvAdviceJournal, "cvAdviceJournal");
    }
}
