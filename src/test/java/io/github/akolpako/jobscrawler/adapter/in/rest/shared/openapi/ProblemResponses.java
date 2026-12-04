package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every error of the API is an RFC 9457 problem: the handlers of the server and Spring itself (an unknown path, an
 * unreadable body) answer with it. The handlers carry no status of their own, so springdoc knows no error answers;
 * each operation gets the ranges {@code 4XX} and {@code 5XX} instead of codes it might never answer.
 */
final class ProblemResponses {

    static final String NAME = "ProblemDetail";
    static final String MEDIA_TYPE = "application/problem+json";

    private ProblemResponses() {}

    static void apply(OpenAPI openApi) {
        if (openApi.getComponents().getSchemas().containsKey(NAME)) {
            throw new IllegalStateException("The document already has a schema " + NAME);
        }
        openApi.getComponents().addSchemas(NAME, problemDetail());
        Operations.all(openApi).values().forEach(operation -> {
            operation.getResponses().addApiResponse("4XX", problem("Refused by the server"));
            operation.getResponses().addApiResponse("5XX", problem("A fault of the server"));
        });
    }

    private static ApiResponse problem(String description) {
        Schema<?> ref = new Schema<>().$ref(Schemas.ref(NAME));
        return new ApiResponse()
                .description(description)
                .content(new Content().addMediaType(MEDIA_TYPE, new MediaType().schema(ref)));
    }

    private static Schema<?> problemDetail() {
        Map<String, Schema> properties = new LinkedHashMap<>();
        properties.put("type", typed("string").format("uri"));
        properties.put("title", typed("string"));
        properties.put("status", typed("integer").format("int32"));
        properties.put("detail", typed("string"));
        properties.put("instance", typed("string").format("uri"));
        properties.put("runIds", typed("array").items(typed("string")));
        Schema<?> schema = typed("object");
        schema.setProperties(properties);
        schema.setRequired(List.of("status"));
        schema.setAdditionalProperties(true);
        return schema;
    }

    private static Schema<?> typed(String type) {
        Schema<?> schema = new Schema<>();
        schema.addType(type);
        return schema;
    }
}
