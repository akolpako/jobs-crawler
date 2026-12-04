package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.Schema;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Splits the named schemas by direction. The server writes every property of a response, {@code null} included, so
 * all of them are required there; a request may leave out a nullable property, which the server reads as
 * {@code null}. A schema with properties reached from both a request and a response could be described truly for
 * only one of them and fails the document.
 */
final class RequiredByDirection {

    private RequiredByDirection() {}

    static void apply(OpenAPI openApi) {
        Map<String, Schema> schemas = openApi.getComponents().getSchemas();
        Set<String> requests = reached(
                schemas,
                Operations.all(openApi).values().stream()
                        .map(Operation::getRequestBody)
                        .filter(Objects::nonNull)
                        .map(body -> body.getContent()));
        Set<String> responses = reached(
                schemas,
                Operations.all(openApi).values().stream()
                        .flatMap(operation -> operation.getResponses().values().stream())
                        .map(response -> response.getContent()));
        Set<String> both = new TreeSet<>(requests);
        both.retainAll(responses);
        both.removeIf(name -> schemas.get(name).getProperties() == null);
        if (!both.isEmpty()) {
            throw new IllegalStateException("Schemas used both by a request and by a response: " + both
                    + "; split each into a request and a response record");
        }
        responses.forEach(name -> requireAll(schemas.get(name)));
    }

    private static void requireAll(Schema<?> schema) {
        if (schema.getProperties() != null) {
            schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
        }
    }

    private static Set<String> reached(Map<String, Schema> schemas, Stream<Content> contents) {
        Deque<Schema<?>> pending = new ArrayDeque<>();
        contents.filter(Objects::nonNull)
                .flatMap(content -> content.values().stream())
                .map(media -> media.getSchema())
                .filter(Objects::nonNull)
                .forEach(pending::add);
        Set<String> reached = new LinkedHashSet<>();
        while (!pending.isEmpty()) {
            Schema<?> schema = pending.pop();
            String ref = schema.get$ref();
            if (ref != null) {
                String name = Schemas.name(ref);
                if (reached.add(name)) {
                    pending.add(Objects.requireNonNull(schemas.get(name), ref));
                }
                continue;
            }
            pending.addAll(children(schema));
        }
        return reached;
    }

    private static List<Schema<?>> children(Schema<?> schema) {
        List<Schema<?>> children = new ArrayList<>();
        if (schema.getProperties() != null) {
            schema.getProperties().values().forEach(children::add);
        }
        if (schema.getItems() != null) {
            children.add(schema.getItems());
        }
        if (schema.getAdditionalProperties() instanceof Schema<?> values) {
            children.add(values);
        }
        Stream.of(schema.getOneOf(), schema.getAnyOf(), schema.getAllOf())
                .filter(Objects::nonNull)
                .forEach(list -> list.forEach(children::add));
        return children;
    }
}
