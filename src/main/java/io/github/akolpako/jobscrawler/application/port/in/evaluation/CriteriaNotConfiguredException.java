package io.github.akolpako.jobscrawler.application.port.in.evaluation;

/** No criteria are saved yet: no preset with criteria was loaded and the user saved none. */
public class CriteriaNotConfiguredException extends IllegalStateException {

    public CriteriaNotConfiguredException() {
        super("Criteria are not configured: load a preset with criteria or save them first");
    }
}
