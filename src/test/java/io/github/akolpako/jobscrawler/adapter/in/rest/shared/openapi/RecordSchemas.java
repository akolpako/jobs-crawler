package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.media.Schema;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Describes a record of {@code adapter.in.rest} by its components: swagger-core does not see the type-use
 * {@code @Nullable} of JSpecify nor the keys of {@link KeysOf}. A nullable component becomes {@code T | null}, every
 * other one is required; a property without a component or a component without a property fails the document,
 * since the server writes exactly the components. Types outside the package ({@code ProblemDetail}, Spring's) are
 * left as swagger-core describes them.
 */
final class RecordSchemas implements ModelConverter {

    static final String REST_PACKAGE = "io.github.akolpako.jobscrawler.adapter.in.rest";

    @Override
    public @Nullable Schema resolve(AnnotatedType type, ModelConverterContext context, Iterator<ModelConverter> chain) {
        if (!chain.hasNext()) {
            return null;
        }
        Schema<?> resolved = chain.next().resolve(type, context, chain);
        Class<?> raw = Json.mapper().constructType(type.getType()).getRawClass();
        if (resolved == null || !raw.isRecord() || !raw.getPackageName().startsWith(REST_PACKAGE)) {
            return resolved;
        }
        Schema<?> model = modelOf(resolved, context);
        describe(raw, model, context);
        return resolved;
    }

    private static Schema<?> modelOf(Schema<?> resolved, ModelConverterContext context) {
        String ref = resolved.get$ref();
        if (ref == null) {
            return resolved;
        }
        Schema<?> model = context.getDefinedModels().get(Schemas.name(ref));
        if (model == null) {
            throw new IllegalStateException("No model for " + ref);
        }
        return model;
    }

    private static void describe(Class<?> record, Schema<?> model, ModelConverterContext context) {
        Map<String, Schema> properties = model.getProperties() == null ? Map.of() : model.getProperties();
        Map<String, RecordComponent> components = new LinkedHashMap<>();
        Arrays.stream(record.getRecordComponents())
                .forEach(component -> components.put(jsonName(component), component));
        if (!properties.keySet().equals(components.keySet())) {
            throw new IllegalStateException(record.getName() + " is described with the properties "
                    + properties.keySet() + " but writes its components " + components.keySet());
        }
        Map<String, Schema> described = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        components.forEach((name, component) -> {
            Schema<?> property = properties.get(name);
            KeysOf keys = component.getAnnotation(KeysOf.class);
            if (keys != null) {
                property = Keys.describe(property, keys, record.getName() + "." + name, new ContextModels(context));
            }
            if (Schemas.isNullable(component.getAnnotatedType())) {
                property = Schemas.nullable(property);
            } else {
                required.add(name);
            }
            described.put(name, property);
        });
        model.setProperties(described);
        model.setRequired(required.isEmpty() ? null : required);
    }

    private static String jsonName(RecordComponent component) {
        JsonProperty property = component.getAnnotation(JsonProperty.class);
        if (property == null) {
            property = component.getAccessor().getAnnotation(JsonProperty.class);
        }
        return property == null || property.value().isEmpty() ? component.getName() : property.value();
    }
}
