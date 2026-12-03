package io.github.akolpako.jobscrawler.application.duplicate;

import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateChoice;
import io.github.akolpako.jobscrawler.domain.duplicate.PairDecision;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.Objects;

/** Stores a vacancy as the check for duplicates decided: merged into the other one, linked to it or on its own. */
public final class DuplicateOutcome {

    private final VacancyRepository vacancies;
    private final VacancyMerge merge;

    public DuplicateOutcome(VacancyRepository vacancies) {
        this.vacancies = vacancies;
        this.merge = new VacancyMerge(vacancies);
    }

    /**
     * Writes {@code judged} with the decision, together with whatever else changed on it since it was read.
     *
     * @param judged the vacancy as read, written only while it is stored with that version
     */
    public void apply(Vacancy judged, DuplicateChoice choice, Instant now) {
        String id = Objects.requireNonNull(judged.id(), "stored vacancy has no id");
        String otherId = choice.candidate().vacancyId();
        PairDecision decision = choice.decision();
        switch (decision.verdict()) {
            case MERGED, MERGED_HIDDEN -> {
                judged.mergeInto(otherId, Actor.SYSTEM, now);
                vacancies.update(judged);
                merge.handOver(id, otherId, Actor.SYSTEM, now);
                return;
            }
            case PARALLEL -> judged.linkDuplicate(link(otherId, decision, DuplicateLink.Kind.PARALLEL));
            case REPOSTED -> judged.linkDuplicate(link(otherId, decision, DuplicateLink.Kind.REPOSTED));
            case DOUBTFUL -> judged.linkDuplicate(link(otherId, decision, DuplicateLink.Kind.DOUBTFUL));
            case NONE -> {
                // Two vacancies, nothing to link.
            }
        }
        vacancies.update(judged);
    }

    private static DuplicateLink link(String otherId, PairDecision decision, DuplicateLink.Kind kind) {
        return new DuplicateLink(otherId, decision.signals().text().containment(), kind);
    }
}
