package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param kind {@code cv}, {@code letter} or {@code other}
 * @param path full path on the user's computer
 */
record FileRequest(
        @KeysOf(FileRef.Kind.class) @Nullable String kind,
        @Nullable String path) {

    /** Empty when {@code files} is {@code null}. */
    static List<FileRef> toDomain(@Nullable List<@Nullable FileRequest> files) {
        if (files == null) {
            return List.of();
        }
        return files.stream()
                .map(file -> Requests.required(file, "file").toDomain())
                .toList();
    }

    private FileRef toDomain() {
        FileRef.Kind fileKind = ApiKeys.parse(FileRef.Kind.class, Requests.required(kind, "kind"), "kind");
        return new FileRef(fileKind, Requests.required(path, "path").strip());
    }
}
