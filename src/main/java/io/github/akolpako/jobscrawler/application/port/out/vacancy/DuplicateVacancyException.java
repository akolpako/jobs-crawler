package io.github.akolpako.jobscrawler.application.port.out.vacancy;

/** A vacancy with the same source and external id is already stored. */
public class DuplicateVacancyException extends RuntimeException {

    public DuplicateVacancyException(String message) {
        super(message);
    }

    public DuplicateVacancyException(String message, Throwable cause) {
        super(message, cause);
    }
}
