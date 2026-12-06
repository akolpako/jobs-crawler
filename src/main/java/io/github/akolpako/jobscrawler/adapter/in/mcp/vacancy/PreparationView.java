package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

record PreparationView(Instant startedAt, @Nullable String notePath, List<FileView> files) {

    static @Nullable PreparationView from(@Nullable Preparation preparation) {
        if (preparation == null) {
            return null;
        }
        return new PreparationView(
                preparation.startedAt(),
                preparation.notePath(),
                preparation.files().stream().map(FileView::from).toList());
    }
}
