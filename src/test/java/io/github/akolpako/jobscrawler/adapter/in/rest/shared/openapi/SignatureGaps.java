package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import static io.swagger.v3.oas.models.PathItem.HttpMethod.DELETE;
import static io.swagger.v3.oas.models.PathItem.HttpMethod.GET;
import static io.swagger.v3.oas.models.PathItem.HttpMethod.POST;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.converter.ResolvedSchema;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.List;
import java.util.Objects;

/** What the signatures of the controllers do not say: media types, codes and bodies decided in the method. */
final class SignatureGaps {

    private static final String ZIP = "application/zip";
    private static final String RUNS_PAGE = "PageResponseObject";

    private SignatureGaps() {}

    static void apply(OpenAPI openApi) {
        Operation logo = Operations.find(openApi, GET, "/api/companies/{id}/logo");
        logo.getResponses().addApiResponse("200", binary("OK", "image/png"));

        Operation export = Operations.find(openApi, GET, "/api/export");
        export.setOperationId("exportExport");
        Parameter scope = export.getParameters().stream()
                .filter(parameter -> "scope".equals(parameter.getName()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("GET /api/export has no parameter scope"));
        Schema<String> scopes = new Schema<>();
        scopes.addType("string");
        scopes.setEnum(List.of("config", "full"));
        scope.setSchema(scopes);
        export.getResponses().addApiResponse("200", binary("OK", ZIP));

        zipBody(Operations.find(openApi, POST, "/api/import"));
        zipBody(Operations.find(openApi, POST, "/api/import/preview"));

        ApiResponses registered =
                Operations.find(openApi, POST, "/api/applications").getResponses();
        ApiResponse ok = Objects.requireNonNull(registered.get("200"), "POST /api/applications has no 200");
        registered.addApiResponse(
                "201", new ApiResponse().description("Created").content(ok.getContent()));

        replace(Operations.find(openApi, DELETE, "/api/places/{id}"), "204", "No Content");
        replace(Operations.find(openApi, POST, "/api/places/{id}/towns"), "202", "Accepted");

        runsPage(openApi);
    }

    private static ApiResponse binary(String description, String mediaType) {
        return new ApiResponse()
                .description(description)
                .content(new Content().addMediaType(mediaType, new MediaType().schema(binarySchema())));
    }

    private static Schema<?> binarySchema() {
        return Schemas.string().format("binary");
    }

    private static void zipBody(Operation operation) {
        operation.requestBody(new RequestBody()
                .required(true)
                .content(new Content().addMediaType(ZIP, new MediaType().schema(binarySchema()))));
    }

    private static void replace(Operation operation, String code, String description) {
        operation.setResponses(new ApiResponses().addApiResponse(code, new ApiResponse().description(description)));
    }

    private static void runsPage(OpenAPI openApi) {
        Schema<?> page = openApi.getComponents().getSchemas().get(RUNS_PAGE);
        if (page == null) {
            throw new IllegalStateException("The document has no schema " + RUNS_PAGE + " of GET /api/runs");
        }
        ResolvedSchema launch = ModelConverters.getInstance(true)
                .resolveAsResolvedSchema(new AnnotatedType(launchResponse()).resolveAsRef(true));
        launch.referencedSchemas.forEach(openApi.getComponents()::addSchemas);
        Schema<?> items = new Schema<>()
                .oneOf(List.of(
                        new Schema<>().$ref(Schemas.ref("LaunchResponse")),
                        new Schema<>().$ref(Schemas.ref("RunResponse"))));
        Schema<?> array = new Schema<>();
        array.addType("array");
        array.setItems(items);
        page.getProperties().put("items", array);
    }

    private static Class<?> launchResponse() {
        try {
            return Class.forName(RecordSchemas.REST_PACKAGE + ".run.LaunchResponse");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("The starts of GET /api/runs moved", e);
        }
    }
}
