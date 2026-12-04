package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springdoc.core.customizers.OpenApiCustomizer;

/**
 * Finishes the document in a fixed order: the problem schema comes last, so that the response rule of
 * {@link RequiredByDirection} does not make all of its properties required.
 */
final class DocumentCustomizer implements OpenApiCustomizer {

    @Override
    public void customise(OpenAPI openApi) {
        openApi.info(new Info().title("jobs-crawler REST API").version("1"));
        openApi.setServers(null);
        ParameterKeys.describe(openApi);
        NonNullParameters.apply(openApi);
        SignatureGaps.apply(openApi);
        OperationIds.checkUnique(openApi);
        RequiredByDirection.apply(openApi);
        ProblemResponses.apply(openApi);
    }
}
