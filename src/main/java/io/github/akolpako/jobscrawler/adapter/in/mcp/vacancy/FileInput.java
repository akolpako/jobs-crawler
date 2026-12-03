package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;

/** A file of an application the agent names: the same input wherever the tools take files. */
public record FileInput(
        @JsonPropertyDescription("cv, letter or other") String kind,

        @JsonPropertyDescription("Full path on the user's computer")
        String path) {

    public FileRef toDomain() {
        return new FileRef(McpKeys.parse(FileRef.Kind.class, kind, "kind"), path.strip());
    }
}
