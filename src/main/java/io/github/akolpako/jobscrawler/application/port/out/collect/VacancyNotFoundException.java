package io.github.akolpako.jobscrawler.application.port.out.collect;

/** The source no longer has the vacancy. */
public class VacancyNotFoundException extends SourceException {

    private final boolean bare;

    public VacancyNotFoundException(String message) {
        this(message, false);
    }

    /**
     * @param bare the site answered "not found" without a page that says so: several such answers in a row may be a
     *     refusal rather than vacancies taken down
     */
    public VacancyNotFoundException(String message, boolean bare) {
        super(message);
        this.bare = bare;
    }

    /** Whether the site answered "not found" without a page that says so. */
    public boolean bare() {
        return bare;
    }
}
