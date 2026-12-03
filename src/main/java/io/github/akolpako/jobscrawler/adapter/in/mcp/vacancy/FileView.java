package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;

public record FileView(String kind, String path) {

    public static FileView from(FileRef file) {
        return new FileView(McpKeys.of(file.kind()), file.path());
    }
}
