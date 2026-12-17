package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.domain.run.RunMark;

/**
 * One collection run of one source: the cards, then the closing of vacancies no search shows any more, then the check
 * of the cards by a model, then the texts, then the check for vacancies taken down. A block
 * stops the source until the cooldown after it ends; the run ends {@code ok} with the mark {@code blocked}. The site's
 * check on every attempt of one request stops the run without a cooldown, with the mark {@code throttled}. When the daily request
 * budget runs out, the run ends {@code ok} with the mark {@code budget}; what it stored stays. A search that fails
 * after the retries fails the run. A dry run only searches.
 */
final class SourceCollection {

    private final CollectProgress progress;
    private final CardIntake cards;
    private final UnseenExpiry expiry;
    private final CardScreening cardCheck;
    private final TextFetch texts;
    private final OpenCheck openCheck;

    SourceCollection(CollectProgress progress, CardIntake cards, Steps steps) {
        this.progress = progress;
        this.cards = cards;
        this.expiry = steps.expiry();
        this.cardCheck = steps.cardCheck();
        this.texts = steps.texts();
        this.openCheck = steps.openCheck();
    }

    String runId() {
        return progress.runId();
    }

    void run() {
        try {
            collect();
        } catch (LostCollectRun e) {
            // Lost the lock: the run was closed by the instance that holds it now.
        }
    }

    /** Ends the run as failed without collecting, for a collection that could not be started. */
    void abort(String reason) {
        try {
            progress.fail(reason);
        } catch (LostCollectRun e) {
            // Lost the lock, see run().
        }
    }

    private void collect() {
        try {
            cards.run();
            if (!progress.dryRun()) {
                expiry.run();
                cardCheck.run();
                texts.run();
                openCheck.run();
            }
            progress.succeed();
        } catch (SourceBlockedException e) {
            progress.blocked(e);
            progress.succeed();
        } catch (SourceThrottledException e) {
            progress.throttled(e);
            progress.succeed();
        } catch (RequestBudgetExhaustedException e) {
            progress.mark(RunMark.BUDGET);
            progress.succeed();
        } catch (LostCollectRun e) {
            throw e;
        } catch (RuntimeException e) {
            progress.fail(e);
        }
    }

    /** The steps that follow the cards; a dry run takes none of them. */
    record Steps(UnseenExpiry expiry, CardScreening cardCheck, TextFetch texts, OpenCheck openCheck) {}
}
