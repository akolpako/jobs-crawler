package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.oas.models.media.Schema;
import java.util.Optional;

record ContextModels(ModelConverterContext context) implements Models {

    @Override
    public Optional<Schema<?>> find(String name) {
        return Optional.ofNullable(context.getDefinedModels().get(name));
    }

    @Override
    public void define(String name, Schema<?> schema) {
        context.defineModel(name, schema);
    }
}
