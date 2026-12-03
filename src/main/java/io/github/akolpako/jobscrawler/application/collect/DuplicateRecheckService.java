package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.duplicate.DuplicateCheck;
import io.github.akolpako.jobscrawler.application.duplicate.DuplicateChecks;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.collect.DuplicateRecheck;
import io.github.akolpako.jobscrawler.application.port.in.collect.RecheckDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs a pass of {@link RecheckDuplicatesUseCase} with the collect lock held, so a collection and the pass never
 * judge the same vacancies at once. A candidate counts as listed when the latest collect run of the vacancy's site
 * that read its search to the end saw it; a site without such a run lists none.
 */
public class DuplicateRecheckService implements RecheckDuplicatesUseCase {

    private static final Logger log = LoggerFactory.getLogger(DuplicateRecheckService.class);

    private final CollectLock collectLock;
    private final CollectJournal journal;
    private final SettingsRepository settings;
    private final DuplicateChecks checks;
    private final VacancyRecheck recheck;

    public DuplicateRecheckService(
            CollectLock collectLock,
            CollectJournal journal,
            SettingsRepository settings,
            DuplicateChecks checks,
            VacancyRecheck recheck) {
        this.collectLock = collectLock;
        this.journal = journal;
        this.settings = settings;
        this.checks = checks;
        this.recheck = recheck;
    }

    @Override
    public DuplicateRecheck recheck() {
        CollectLock.Held held =
                collectLock.tryAcquire().orElseThrow(() -> new CollectionInProgressException(journal.runningIds()));
        try {
            DuplicateRecheck done = pass(journal.now());
            log.info(
                    "Recheck of duplicates {}: {} in review, {} skipped, {} alone, {}, {} errors",
                    done.passId(),
                    done.reviewed(),
                    done.skipped(),
                    done.alone(),
                    done.verdicts(),
                    done.errors().size());
            return done;
        } finally {
            held.release();
        }
    }

    private DuplicateRecheck pass(Instant now) {
        Settings current = settings.find().orElseThrow(SettingsNotConfiguredException::new);
        DuplicateCheck check = checks.check(current);
        String passId = "recheck-" + now;
        List<Vacancy> review = recheck.review();
        Map<String, Instant> searchedFrom = new HashMap<>();
        Map<PairVerdict, Integer> verdicts = new EnumMap<>(PairVerdict.class);
        List<String> errors = new ArrayList<>();
        int skipped = 0;
        int alone = 0;
        for (Vacancy vacancy : review) {
            String id = Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
            Instant from = searchedFrom.computeIfAbsent(
                    VacancyRecheck.siteOf(vacancy),
                    site -> journal.lastSearchStart(site).orElse(now));
            switch (recheck.recheck(id, check, from, passId, now)) {
                case VacancyRecheck.Result.Skipped _ -> skipped++;
                case VacancyRecheck.Result.Alone _ -> alone++;
                case VacancyRecheck.Result.Decided decided -> verdicts.merge(decided.verdict(), 1, Integer::sum);
                case VacancyRecheck.Result.Failed failed -> errors.add(failed.error());
            }
        }
        return new DuplicateRecheck(passId, review.size(), skipped, alone, verdicts, errors);
    }
}
