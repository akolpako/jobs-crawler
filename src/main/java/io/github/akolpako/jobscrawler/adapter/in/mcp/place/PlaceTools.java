package io.github.akolpako.jobscrawler.adapter.in.mcp.place;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** Merging two places the user calls one, from the chat. */
@Component
public class PlaceTools {

    private final ManagePlacesUseCase places;
    private final ToolResults results;

    PlaceTools(ManagePlacesUseCase places, ToolResults results) {
        this.places = places;
        this.results = results;
    }

    @McpTool(
            name = "place_merge",
            description = """
            Merges two places the user said are one (Genf and Genève): the place is removed, its spellings, the \
            places of its vacancies, the source locations linked to it and the places inside it move to the place \
            it is merged into (what a source sends to its site stays as it is); a place inside \
            it named like one inside the kept place is merged into that one, down the tree. Call it only on the \
            user's word, never on your own judgement: a place that looks like another is shown to the user first. \
            Refused for places of different kinds and for countries. Returns the kept place.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = true,
                            idempotentHint = false,
                            openWorldHint = false))
    CallToolResult merge(
            @McpToolParam(description = "The place to merge away") String id,
            @McpToolParam(description = "The place to keep") String into) {
        return results.call("place_merge", () -> PlaceView.from(places.merge(into.strip(), id.strip())));
    }
}
