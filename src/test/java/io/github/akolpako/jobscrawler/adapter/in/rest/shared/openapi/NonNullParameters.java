package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import java.util.Set;

/**
 * Takes {@code null} out of the types of request parameters. A parameter bound from a {@code @Nullable} component of a
 * parameter record comes out nullable, but a query has no null: an optional parameter is one the client leaves out.
 */
final class NonNullParameters {

    private static final String NULL = "null";

    private NonNullParameters() {}

    static void apply(OpenAPI openApi) {
        Operations.all(openApi).values().stream()
                .filter(operation -> operation.getParameters() != null)
                .flatMap(operation -> operation.getParameters().stream())
                .map(Parameter::getSchema)
                .forEach(NonNullParameters::withoutNull);
    }

    private static void withoutNull(Schema<?> schema) {
        Set<String> types = schema.getTypes();
        if (types != null) {
            types.remove(NULL);
        }
    }
}
