package io.github.akolpako.jobscrawler.adapter.out.model;

import java.util.Objects;
import tools.jackson.databind.JsonNode;

/**
 * The tool by whose call the model gives its answer, in the shape of {@code schema}.
 *
 * @param forced whether the model is made to call it; a model that cannot be made is asked to, once more when it
 *     ends its turn without the call
 */
public record ReplyTool(String name, String description, JsonNode schema, boolean forced) {

    public ReplyTool {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(schema, "schema");
    }

    /** What a model that ended its turn without the call is told, once. */
    public String askForCall() {
        return "Give your answer now by calling the tool " + name + ".";
    }
}
