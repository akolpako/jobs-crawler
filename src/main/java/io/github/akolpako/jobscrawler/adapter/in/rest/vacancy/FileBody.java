package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;

public record FileBody(String kind, String path) {

    public static FileBody from(FileRef file) {
        return new FileBody(ApiKeys.of(file.kind()), file.path());
    }
}
