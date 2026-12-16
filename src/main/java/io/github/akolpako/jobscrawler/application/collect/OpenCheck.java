package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Asks the site whether the vacancies waiting for the user are still open, with the postings merged into them: a
 * vacancy closes when every posting of its group is gone. One the searches of this run returned is open and is not
 * asked about, nor one this site already took down while another site still has it; the others go longest unseen
 * first, and one still open counts as seen now, so the next run starts with those this one did not get to. Comes after
 * the texts: fresh vacancies go first.
 */
final class OpenCheck {

    /** The user may still act on these, so a vacancy taken down must show as closed. */
    private static final List<VacancyStatus> OPEN_FOR_USER =
            List.of(VacancyStatus.NEW, VacancyStatus.SHORTLISTED, VacancyStatus.PREPARING, VacancyStatus.PREPARED);

    private static final Set<VacancyStatus> OPEN_PRIMARY = Set.copyOf(OPEN_FOR_USER);

    private final SourceRun run;
    private final VacancyPages pages;
    private final VacancyRepository vacancies;

    OpenCheck(SourceRun run, VacancyPages pages, VacancyRepository vacancies) {
        this.run = run;
        this.pages = pages;
        this.vacancies = vacancies;
    }

    void run() {
        Instant searchedFrom = run.progress().startedAt();
        List<Vacancy> open = OPEN_FOR_USER.stream()
                .flatMap(status -> vacancies.findByStatus(status).stream())
                .toList();
        Set<String> openIds =
                open.stream().map(Vacancy::id).filter(Objects::nonNull).collect(Collectors.toSet());
        List<Vacancy> merged = vacancies.findByStatus(VacancyStatus.MERGED).stream()
                .filter(vacancy ->
                        vacancy.mergedInto().filter(openIds::contains).isPresent())
                .toList();
        List<SourceVacancy> queue = Stream.concat(pages.postings(open).stream(), pages.postings(merged).stream())
                .filter(pending -> !pending.ref().gone() && pending.lastSeenAt().isBefore(searchedFrom))
                .sorted(Comparator.comparing(SourceVacancy::lastSeenAt))
                .toList();
        pages.askEach(
                queue,
                pending -> SiteRequest.posting(
                        pending.externalId(), () -> run.source().isOpen(pending.externalId()), stillOpen -> !stillOpen),
                this::take);
    }

    private void take(SourceVacancy pending, Boolean open) {
        if (open) {
            vacancies.markSeen(
                    run.sourceId(), Set.of(pending.externalId()), run.clock().instant());
            return;
        }
        pages.takeDown(pending, OPEN_PRIMARY);
        run.progress().progress();
    }
}
