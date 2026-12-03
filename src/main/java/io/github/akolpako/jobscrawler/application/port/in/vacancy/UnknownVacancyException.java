package io.github.akolpako.jobscrawler.application.port.in.vacancy;

/** A request names a vacancy that is not stored. */
public class UnknownVacancyException extends RuntimeException {

    private final String id;

    public UnknownVacancyException(String id) {
        super("Unknown vacancy '" + id + "'");
        this.id = id;
    }

    /** The vacancy the request named. */
    public String id() {
        return id;
    }
}
