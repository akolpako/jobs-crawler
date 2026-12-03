package io.github.akolpako.jobscrawler.application.port.out.collect;

/** The source no longer has the vacancy. */
public class VacancyNotFoundException extends SourceException {

    public VacancyNotFoundException(String message) {
        super(message);
    }
}
