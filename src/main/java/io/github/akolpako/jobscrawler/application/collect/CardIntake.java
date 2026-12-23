package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.company.CompanyRegistry;
import io.github.akolpako.jobscrawler.application.place.PlaceLocator;
import io.github.akolpako.jobscrawler.application.port.out.collect.SearchPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.SearchQuery;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyCard;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Searches every query of the source page by page and stores the cards not seen before. A card seen before gets
 * its {@code lastSeenAt}, which the check for taken-down vacancies relies on, and the logo it shows when its
 * stored posting has none. A card whose address is the link of an application counts as seen. A stored card gets
 * its company from the {@link CompanyRegistry}; a card of a blocked company is stored {@code filtered}. A stored
 * card gets the places of its city from the {@link PlaceLocator}, which looks a new spelling up in the directory
 * of places; when looking them up fails, the cards are stored without places and the error goes to the run. A dry
 * run stores nothing and creates no company or spelling. Searches that found no card where the source's recent
 * ones found some mark the run {@code empty}. A search in a location the source refuses is not sent: its refusal
 * goes to the run's errors, and it does not count for {@code empty}. A refused location is reported once, whatever
 * the number of keywords.
 */
final class CardIntake {

    private final SourceRun run;
    private final Settings settings;
    private final Set<String> appliedLinks;
    private final VacancyRepository vacancies;
    private final CompanyRegistry companies;
    private final PlaceLocator places;
    private final SeenAgain seenAgain;
    private final Set<String> handledIds = new HashSet<>();
    private final Set<String> refusedLocations = new HashSet<>();
    private int found;

    CardIntake(
            SourceRun run,
            Settings settings,
            Set<String> appliedLinks,
            VacancyRepository vacancies,
            Registries registries) {
        this.run = run;
        this.settings = settings;
        this.appliedLinks = appliedLinks;
        this.vacancies = vacancies;
        this.companies = registries.companies();
        this.places = registries.places();
        this.seenAgain = new SeenAgain(run, vacancies);
    }

    void run() {
        int searched = 0;
        for (SearchQuery query : run.config().searches()) {
            Optional<Message> refusal = refusal(query);
            if (refusal.isPresent()) {
                reportOnce(query, refusal.get());
                continue;
            }
            search(query);
            searched++;
        }
        if (searched > 0 && run.cardsExpected().isEmptyAnswer(found)) {
            run.progress().mark(RunMark.EMPTY);
        }
    }

    /** One refused location is one error of the run, however many keywords search in it. */
    private void reportOnce(SearchQuery query, Message refusal) {
        if (refusedLocations.add(Objects.requireNonNull(query.location()))) {
            run.progress().addError(refusal.in(MainLanguage.EN));
        }
    }

    /** Why the source cannot search in the query's location; a search without one is never refused. */
    private Optional<Message> refusal(SearchQuery query) {
        String location = query.location();
        return location == null ? Optional.empty() : run.source().locationRefusal(location);
    }

    /** Pages through one query; reaching {@code limits.pagesPerQuery} marks the run {@code page_cap}. */
    private void search(SearchQuery query) {
        for (int page = 0; ; page++) {
            int number = page;
            SearchPage result = run.caller()
                    .call(SiteRequest.search(
                            query, number + 1, () -> run.source().search(query, run.period(), number)));
            accept(result.cards());
            run.progress().progress();
            if (result.last() || result.cards().isEmpty()) {
                return;
            }
            if (page + 1 == run.config().limits().pagesPerQuery()) {
                run.progress().mark(RunMark.PAGE_CAP);
                return;
            }
        }
    }

    private void accept(List<VacancyCard> cards) {
        CollectProgress progress = run.progress();
        progress.found(cards.size());
        found += cards.size();
        List<VacancyCard> fresh =
                cards.stream().filter(card -> handledIds.add(card.externalId())).toList();
        List<String> ids = fresh.stream().map(VacancyCard::externalId).toList();
        Set<String> known = vacancies.findKnownExternalIds(run.sourceId(), ids);
        Instant now = run.clock().instant();
        if (!progress.dryRun()) {
            vacancies.markSeen(run.sourceId(), known, now);
            seenAgain.reopen(known, now);
            vacancies.addLogoLinks(run.sourceId(), logos(fresh, known));
            vacancies.shortenRoles(run.sourceId(), roles(fresh, known));
        }
        List<VacancyCard> unseenCards = fresh.stream()
                .filter(card -> !known.contains(card.externalId()) && !appliedLinks.contains(card.url()))
                .toList();
        Map<String, Company> employers = employers(unseenCards);
        Optional<Map<String, List<String>>> found = places(unseenCards);
        Map<String, List<String>> located = found.orElseGet(Map::of);
        for (VacancyCard card : unseenCards) {
            store(card, employers, located, now);
        }
        found.ifPresent(places -> catchUp(unseenCards, places.keySet()));
    }

    /** The logos the cards seen before show, which their stored postings may not have yet. */
    private static Map<String, String> logos(List<VacancyCard> cards, Set<String> known) {
        Map<String, String> logos = new HashMap<>();
        for (VacancyCard card : cards) {
            String logo = card.logoUrl();
            if (logo != null && known.contains(card.externalId())) {
                logos.put(card.externalId(), logo);
            }
        }
        return logos;
    }

    /** The titles the cards seen before show, which may be shorter than the stored ones now. */
    private static Map<String, String> roles(List<VacancyCard> cards, Set<String> known) {
        Map<String, String> roles = new HashMap<>();
        cards.stream()
                .filter(card -> known.contains(card.externalId()))
                .forEach(card -> roles.put(card.externalId(), card.role()));
        return roles;
    }

    private Map<String, Company> employers(List<VacancyCard> cards) {
        if (run.progress().dryRun()) {
            return Map.of();
        }
        return companies.resolve(
                cards.stream()
                        .map(VacancyCard::company)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList(),
                settings.companyNames());
    }

    /** The places of the cards' cities by the keys of their spellings; empty when they are not looked up. */
    private Optional<Map<String, List<String>>> places(List<VacancyCard> cards) {
        if (run.progress().dryRun()) {
            return Optional.empty();
        }
        try {
            return Optional.of(places.locate(cities(cards)));
        } catch (RuntimeException e) {
            run.progress().addError("Places of the cards not looked up: " + e);
            return Optional.empty();
        }
    }

    /** A spelling may be recognised while the page is stored: its cards get the places now. */
    private void catchUp(List<VacancyCard> cards, Set<String> located) {
        try {
            places.catchUp(cities(cards).stream()
                    .filter(city -> PlaceKey.of(city).filter(located::contains).isEmpty())
                    .toList());
        } catch (RuntimeException e) {
            run.progress().addError("Places of the stored cards not looked up: " + e);
        }
    }

    private static List<String> cities(List<VacancyCard> cards) {
        return cards.stream()
                .map(VacancyCard::city)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private void store(
            VacancyCard card, Map<String, Company> employers, Map<String, List<String>> located, Instant now) {
        CollectProgress progress = run.progress();
        progress.unseen();
        String name = card.company();
        Company company = name == null ? null : employers.get(name);
        Vacancy vacancy = Vacancy.discover(
                card, settings.titleRules(), company == null ? null : company.id(), progress.launchId(), now);
        if (vacancy.status() == VacancyStatus.TITLE_REJECTED) {
            progress.titleRejected();
        } else if (company != null && company.blocked() != null) {
            vacancy.filterOutBlocked(now);
        }
        PlaceKey.of(vacancy.city()).map(located::get).ifPresent(vacancy::locate);
        if (!progress.dryRun()) {
            vacancies.insert(vacancy);
            progress.saved();
        }
    }
}
