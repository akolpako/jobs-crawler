package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param notePath full path on the user's computer; {@code null} when the skill named none
 * @param cvCheck  {@code null} when no check of the current CV file is recorded
 */
record PreparationBody(
        Instant startedAt,
        @Nullable String notePath,
        List<FileBody> files,
        @Nullable CvCheckBody cvCheck) {

    static @Nullable PreparationBody from(@Nullable Preparation preparation) {
        if (preparation == null) {
            return null;
        }
        CvCheck check = preparation.cvCheck();
        return new PreparationBody(
                preparation.startedAt(),
                preparation.notePath(),
                preparation.files().stream().map(FileBody::from).toList(),
                check == null ? null : CvCheckBody.from(check));
    }
}
