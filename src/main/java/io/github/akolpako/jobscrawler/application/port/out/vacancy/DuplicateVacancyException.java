package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import io.github.akolpako.jobscrawler.domain.shared.Message;

/**
 * A vacancy with the same source and external id is already stored.
 */
public class DuplicateVacancyException extends LocalizedException {

    public DuplicateVacancyException(Message message) {
        super(message, null);
    }

    public DuplicateVacancyException(Message message, Throwable cause) {
        super(message, cause);
    }
}
