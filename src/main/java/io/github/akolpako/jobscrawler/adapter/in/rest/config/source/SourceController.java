package io.github.akolpako.jobscrawler.adapter.in.rest.config.source;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.NotFoundException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.RemoveSourceUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ResetSourceLimitsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import java.util.List;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Queries and limits of the sources. Sources are code: a config is not added, and is removed only when its adapter is
 * gone from the server.
 */
@RestController
@RequestMapping("/api/sources")
public class SourceController {

    private final ConfigureUseCase configure;
    private final ResetSourceLimitsUseCase limits;
    private final RemoveSourceUseCase removal;

    SourceController(ConfigureUseCase configure, ResetSourceLimitsUseCase limits, RemoveSourceUseCase removal) {
        this.configure = configure;
        this.limits = limits;
        this.removal = removal;
    }

    /** Ordered by source id. */
    @GetMapping
    List<SourceBody> list() {
        return configure.sources().stream().map(SourceBody::from).toList();
    }

    /**
     * Replaces the config of the source stored with the {@code version} of the body and answers it as stored; 404 for
     * a source without a config, 409 when someone saved in between, 400 for a location of an unknown place.
     */
    @PutMapping("/{id}")
    SourceBody put(@PathVariable String id, @RequestBody SourceUpdate body) {
        try {
            configure.saveSource(body.toDomain(id, configure::locationAt, () -> checksCards(id)));
        } catch (UnknownSourceException e) {
            throw new NotFoundException(RestRefusal.NO_SOURCE.with(id));
        }
        return stored(id)
                .map(SourceBody::from)
                .orElseThrow(() -> new NotFoundException(RestRefusal.NO_SOURCE.with(id)));
    }

    /**
     * Removes the config of a source without an adapter, stored with {@code version}; 404 for a source without a
     * config, 409 when this server has its adapter, a run of it is going or someone saved in between. The vacancies
     * collected from it stay.
     */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable String id, @RequestParam long version) {
        try {
            removal.remove(id, version);
        } catch (UnknownSourceException e) {
            throw new NotFoundException(RestRefusal.NO_SOURCE.with(id));
        }
        return ResponseEntity.noContent().build();
    }

    /**
     * Resets today's requests, the interval and the cooldown after blocks of the source and answers it; 400 for
     * an unknown source or one without an adapter, 409 with {@code runIds} while a collection runs.
     */
    @PostMapping("/{id}/reset-limits")
    SourceBody resetLimits(@PathVariable String id) {
        return SourceBody.from(limits.resetLimits(id));
    }

    private boolean checksCards(String id) {
        return stored(id).map(overview -> overview.config().cardCheck()).orElse(false);
    }

    private Optional<SourceOverview> stored(String id) {
        return configure.sources().stream()
                .filter(overview -> overview.config().id().equals(id))
                .findFirst();
    }
}
