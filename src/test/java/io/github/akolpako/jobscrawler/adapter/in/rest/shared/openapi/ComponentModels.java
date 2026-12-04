package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.media.Schema;
import java.util.Optional;

record ComponentModels(Components components) implements Models {

    @Override
    public Optional<Schema<?>> find(String name) {
        return Optional.ofNullable(components.getSchemas()).map(schemas -> schemas.get(name));
    }

    @Override
    public void define(String name, Schema<?> schema) {
        components.addSchemas(name, schema);
    }
}
