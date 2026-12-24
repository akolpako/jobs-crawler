package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ConflictException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.QueryPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.SearchPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownPlaceException;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownSpellingException;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicatePlaceException;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The places and the spellings of the sites: the tree for the user, the spellings waiting for the user, marking a
 * spelling and correcting a place. Marking a spelling gives its vacancies its places at once.
 */
@RestController
@RequestMapping("/api")
class PlaceController {

    private final QueryPlacesUseCase query;
    private final ManagePlacesUseCase manage;
    private final SearchPlacesUseCase search;
    private final TownFilesUseCase towns;

    PlaceController(
            QueryPlacesUseCase query, ManagePlacesUseCase manage, SearchPlacesUseCase search, TownFilesUseCase towns) {
        this.query = query;
        this.manage = manage;
        this.search = search;
        this.towns = towns;
    }

    @GetMapping("/places")
    PlacesResponse places() {
        return PlacesResponse.from(query.overview());
    }

    /**
     * The places one of whose names starts with {@code q}: the stored ones, and the countries, regions and cities the
     * server knows beyond them with the path that stores each. {@code kinds} limits what is found, for a place a new
     * one stands in: {@code country,region} for a city, {@code city} for a district.
     */
    @GetMapping("/places/search")
    PlaceSearchResponse search(
            @RequestParam String q,
            @KeysOf(PlaceKind.class) @RequestParam(required = false) @Nullable List<String> kinds) {
        Set<PlaceKind> asked = kinds == null
                ? Set.of()
                : kinds.stream()
                        .flatMap(value -> Arrays.stream(value.split(",")))
                        .map(String::strip)
                        .filter(value -> !value.isEmpty())
                        .map(value -> ApiKeys.parse(PlaceKind.class, value, "kind"))
                        .collect(Collectors.toSet());
        return PlaceSearchResponse.from(search.search(q, asked));
    }

    /**
     * The spellings the agent was unsure about or found ambiguous and those whose mark the user took off; new ones
     * waiting for the agent are not listed.
     */
    @GetMapping("/places/unresolved")
    List<SpellingCountResponse> unresolved() {
        return query.unresolved().stream().map(SpellingCountResponse::from).toList();
    }

    /** The spellings the user decided get no place, by key; one leaves the list when it is resolved or unmarked. */
    @GetMapping("/places/no-place")
    List<SpellingCountResponse> noPlace() {
        return query.withoutPlace().stream().map(SpellingCountResponse::from).toList();
    }

    @PostMapping("/places/resolve")
    SpellingBody resolve(@RequestBody ResolveRequest request) {
        String key = Requests.required(request.key(), "key");
        return respond(() -> SpellingBody.from(manage.resolve(key, request.toAnswer(), Actor.USER)));
    }

    /**
     * The place a path names, for a place added without a spelling: the stored one, or a new one made by the user
     * with the missing places above it. A path that ends in a region holding a city of its name answers that city.
     */
    @PostMapping("/places")
    PlaceResponse create(@RequestBody PlaceCreateRequest request) {
        List<StepRequest> path = Requests.required(request.path(), "path");
        List<PlaceStep> steps = Requests.build(
                RestRefusal.INVALID_PATH,
                () -> path.stream().map(StepRequest::toStep).toList());
        return respond(() -> PlaceResponse.from(manage.create(steps, Actor.USER)));
    }

    /**
     * Renames or moves the place stored with the request's {@code version}; 409 when it changed. A city and the
     * region of its name are renamed together.
     */
    @PatchMapping("/places/{id}")
    PlaceResponse patch(@PathVariable String id, @RequestBody PlacePatchRequest request) {
        long version = Requests.required(request.version(), "version");
        return respond(() -> PlaceResponse.from(manage.edit(id, request.toEdit(), version)));
    }

    /**
     * Deletes the place stored with {@code version} when nothing holds it; 409 with what holds it otherwise. A city
     * goes with the region of its name, a country with the file of its towns.
     */
    @DeleteMapping("/places/{id}")
    ResponseEntity<Void> delete(@PathVariable String id, @RequestParam long version) {
        respond(() -> {
            manage.delete(id, version);
            return id;
        });
        return ResponseEntity.noContent().build();
    }

    /** Downloads the file of a country's towns, the first one or again; the download runs in the background. */
    @PostMapping("/places/{id}/towns")
    ResponseEntity<Void> downloadTowns(@PathVariable String id) {
        respond(() -> {
            towns.download(id);
            return id;
        });
        return ResponseEntity.accepted().build();
    }

    /**
     * Merges another place into this one: its spellings, the places of its vacancies, the source locations linked to
     * it and the places in it move here, and it is removed; the query a source sends stays. Answers this place as stored.
     */
    @PostMapping("/places/{id}/merge")
    PlaceResponse merge(@PathVariable String id, @RequestBody PlaceMergeRequest request) {
        String other = Requests.required(request.placeId(), "placeId");
        return respond(() -> PlaceResponse.from(manage.merge(id, other)));
    }

    /** Takes the marking off a spelling: its vacancies lose their places and it waits for the agent again. */
    @DeleteMapping("/place-aliases/{key}")
    SpellingBody unmark(@PathVariable String key) {
        return respond(() -> SpellingBody.from(manage.unmark(key)));
    }

    private static <T> T respond(Supplier<T> change) {
        try {
            return change.get();
        } catch (UnknownPlaceException | UnknownSpellingException e) {
            throw new NotFoundException(e.message());
        } catch (DuplicatePlaceException e) {
            throw new ConflictException(e.message());
        }
    }
}
