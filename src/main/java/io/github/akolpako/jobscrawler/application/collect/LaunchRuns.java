package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.company.CompanyLogoService;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.place.RecognizeSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stores the runs of one start of the collector under a shared launch id. A source whose previous run started less
 * than {@code limits.minIntervalMinutes} ago, or that is cooling down after blocks, ends skipped at once and sends no
 * request, unless the command forces the collection. After the last source of a collection that is not a dry run, the logos its postings showed are
 * downloaded for the companies that have none, still under the collect lock. Beside such a collection the spellings of
 * places stored before and still waiting are looked up in the directory again.
 */
public final class LaunchRuns {

    private static final Logger log = LoggerFactory.getLogger(LaunchRuns.class);

    private final CollectJournal journal;
    private final SourceCollections collections;
    private final CompanyLogoService logos;
    private final RecognizeSpellingsUseCase spellings;
    private final TownFilesUseCase townFiles;

    public LaunchRuns(
            CollectJournal journal,
            SourceCollections collections,
            CompanyLogoService logos,
            RecognizeSpellingsUseCase spellings,
            TownFilesUseCase townFiles) {
        this.journal = journal;
        this.collections = collections;
        this.logos = logos;
        this.spellings = spellings;
        this.townFiles = townFiles;
    }

    /** When storing fails midway, the runs stored so far end failed and skipped. */
    PreparedLaunch open(
            List<SelectedSource> selected,
            CollectCommand command,
            Settings settings,
            Set<String> appliedLinks,
            Instant now) {
        String launchId = UUID.randomUUID().toString();
        List<String> runIds = new ArrayList<>();
        List<Run> inserted = new ArrayList<>();
        List<SourceCollection> ready = new ArrayList<>();
        try {
            for (SelectedSource source : selected) {
                String id = source.config().id();
                Optional<NextRun> next =
                        command.force() ? Optional.empty() : journal.coolingUntil(source.config(), now);
                Run run = journal.start(id, command, launchId, now);
                inserted.add(run);
                runIds.add(Objects.requireNonNull(run.id(), "inserted run has no id"));
                if (next.isPresent()) {
                    int minInterval = source.config().limits().minIntervalMinutes();
                    String reason = skipReason(source.adapter().badge().name(), minInterval, next.get());
                    inserted.set(inserted.size() - 1, journal.skip(run, next.get(), minInterval, reason, now));
                    continue;
                }
                ready.add(collections.create(source.adapter(), source.config(), settings, appliedLinks, run));
            }
        } catch (RuntimeException e) {
            journal.abandon(inserted, e, now);
            throw e;
        }
        return command.dryRun() || ready.isEmpty()
                ? new PreparedLaunch(runIds, ready, () -> {}, () -> {})
                : new PreparedLaunch(runIds, ready, this::preparePlaces, this::fetchLogos);
    }

    /** A country may have become the user's since its place was stored: its towns are asked for first. */
    private void preparePlaces() {
        townFiles.requestAbsent();
        spellings.recognizeWaiting();
    }

    /**
     * The logos the postings showed, for companies that have none. A logo is no part of the runs: a failure is only
     * logged, and the next collection tries again.
     */
    private void fetchLogos() {
        try {
            int tried = logos.fetchFromPostings();
            if (tried > 0) {
                log.info("Logos of {} companies downloaded or refused", tried);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            log.warn("Logos of companies not downloaded", e);
        }
    }

    private static String skipReason(String name, int minIntervalMinutes, NextRun next) {
        return switch (next) {
            case NextRun.Interval interval ->
                "The previous run of " + name + " started less than " + length(minIntervalMinutes)
                        + " ago, the source is skipped; the next run is allowed from " + interval.at();
            case NextRun.Blocked blocked ->
                name + " blocked the last " + blocked.inARow()
                        + (blocked.inARow() == 1 ? " attempt" : " attempts in a row") + ", the source is cooling down"
                        + " and skipped; the next run is allowed from " + blocked.at();
        };
    }

    private static String length(int minutes) {
        boolean hours = minutes % 60 == 0;
        int count = hours ? minutes / 60 : minutes;
        return count + (hours ? " hour" : " minute") + (count == 1 ? "" : "s");
    }
}
