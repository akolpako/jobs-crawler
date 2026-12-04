package io.github.akolpako.jobscrawler.application.port.in.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.PreparationChange;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyRefusal;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the skill reports while it prepares an application.
 *
 * @param status   {@code preparing} when the preparation starts or goes on, {@code prepared} when it is ready to send
 * @param notePath full path of the note; {@code null} keeps the stored one
 * @param files    full paths of the files made so far; empty keeps the stored ones
 * @param cvCheck  the check of a CV file of the preparation; {@code null} keeps the stored one while its file stays
 */
public record PreparationUpdate(
        VacancyStatus status, @Nullable String notePath, List<FileRef> files, CvCheck.@Nullable Result cvCheck) {

    public PreparationUpdate {
        Objects.requireNonNull(status, "status");
        if (status != VacancyStatus.PREPARING && status != VacancyStatus.PREPARED) {
            throw new InvalidValueException(VacancyRefusal.PREPARATION_STATUS.with(status.toString()));
        }
        files = List.copyOf(files);
    }

    /** An update of the paths only. */
    public PreparationUpdate(VacancyStatus status, @Nullable String notePath, List<FileRef> files) {
        this(status, notePath, files, null);
    }

    /** What the vacancy's preparation takes of the update. */
    public PreparationChange change() {
        return new PreparationChange(notePath, files, cvCheck);
    }
}
