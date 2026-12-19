package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ManageModelKeyUseCase;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The key of the provider of the AI settings. No answer carries the key; saving it asks the provider about it first,
 * and a key it refuses is not stored.
 */
@RestController
@RequestMapping("/api/model/key")
class ModelKeyController {

    private final ManageModelKeyUseCase keys;

    ModelKeyController(ManageModelKeyUseCase keys) {
        this.keys = keys;
    }

    @GetMapping
    ModelKeyBody get() {
        return keys.key().map(ModelKeyBody::from).orElseGet(() -> ModelKeyBody.none(keys.provider()));
    }

    @PutMapping
    ModelKeyBody put(@RequestBody ModelKeyRequest body) {
        return ModelKeyBody.from(keys.saveKey(body.toDomain()));
    }

    /** Asks the provider for the models of the key: 400 when it refuses the key, 503 when it cannot be asked. */
    @PostMapping("/check")
    ModelKeyBody check() {
        return ModelKeyBody.from(keys.checkKey());
    }

    /** Answers the provider without a key, whether it had one or not. */
    @DeleteMapping
    ModelKeyBody delete() {
        keys.deleteKey();
        return ModelKeyBody.none(keys.provider());
    }
}
