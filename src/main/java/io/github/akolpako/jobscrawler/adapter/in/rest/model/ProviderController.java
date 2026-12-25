package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.model.ManageProvidersUseCase;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The access to each provider. Every answer is the provider as {@code /api/model/options} gives it, never its key. */
@RestController
@RequestMapping("/api/model/providers/{provider}")
class ProviderController {

    private final ManageProvidersUseCase providers;

    ProviderController(ManageProvidersUseCase providers) {
        this.providers = providers;
    }

    /** Asks the provider about the key before storing it: 400 when it refuses the key, and nothing is stored. */
    @PutMapping
    ProviderOptionBody put(
            @PathVariable @KeysOf(ProviderKind.class) String provider, @RequestBody ModelKeyRequest body) {
        return ProviderOptionBody.from(providers.save(kind(provider), ProviderAccess.of(body.toDomain())));
    }

    /** Asks the provider about the stored key: 400 when it refuses the key, 503 when it cannot be asked. */
    @PostMapping("/check")
    ProviderOptionBody check(@PathVariable @KeysOf(ProviderKind.class) String provider) {
        return ProviderOptionBody.from(providers.check(kind(provider)));
    }

    /**
     * Answers 409 with the tasks while saved choices use the provider, unless {@code release} frees them: a task that
     * may be off is switched off, the others are left without a model.
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(
            @PathVariable @KeysOf(ProviderKind.class) String provider,
            @RequestParam(defaultValue = "false") boolean release) {
        providers.delete(kind(provider), release);
    }

    private static ProviderKind kind(String provider) {
        return ApiKeys.parse(ProviderKind.class, provider, "provider");
    }
}
