package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import java.util.LinkedHashMap;
import java.util.Map;

/** The operations of a document by {@code METHOD /path}. */
final class Operations {

    private Operations() {}

    static Map<String, Operation> all(OpenAPI openApi) {
        Map<String, Operation> all = new LinkedHashMap<>();
        openApi.getPaths()
                .forEach((path, item) -> item.readOperationsMap()
                        .forEach((method, operation) -> all.put(method + " " + path, operation)));
        return all;
    }

    static Operation find(OpenAPI openApi, PathItem.HttpMethod method, String path) {
        PathItem item = openApi.getPaths().get(path);
        Operation operation = item == null ? null : item.readOperationsMap().get(method);
        if (operation == null) {
            throw new IllegalStateException("The document has no operation " + method + " " + path);
        }
        return operation;
    }
}
