package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import java.util.HashMap;
import java.util.Map;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;

/**
 * Names an operation after its controller and method ({@code vacancySetStatus}), so that a new controller does not
 * rename the operations of others the way the order of scanning does.
 */
final class OperationIds implements OperationCustomizer {

    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        String controller = handlerMethod.getBeanType().getSimpleName();
        String resource = StringUtils.uncapitalize(controller.replaceFirst("Controller$", ""));
        return operation.operationId(
                resource + StringUtils.capitalize(handlerMethod.getMethod().getName()));
    }

    static void checkUnique(OpenAPI openApi) {
        Map<String, String> seen = new HashMap<>();
        Operations.all(openApi).forEach((where, operation) -> {
            String id = operation.getOperationId();
            String other = seen.put(id, where);
            if (other != null || id.matches(".*_\\d+$")) {
                throw new IllegalStateException("operationId " + id + " of " + where + " is not unique");
            }
        });
    }
}
