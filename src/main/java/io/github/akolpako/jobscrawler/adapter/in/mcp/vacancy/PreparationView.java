package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param cvCheck {@code null} when no check of the current CV file is recorded */
record PreparationView(
        Instant startedAt,
        @Nullable String notePath,
        List<FileView> files,
        @Nullable CvCheckView cvCheck) {

    static @Nullable PreparationView from(@Nullable Preparation preparation) {
        if (preparation == null) {
            return null;
        }
        CvCheck check = preparation.cvCheck();
        return new PreparationView(
                preparation.startedAt(),
                preparation.notePath(),
                preparation.files().stream().map(FileView::from).toList(),
                check == null ? null : CvCheckView.from(check));
    }
}
