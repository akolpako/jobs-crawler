package io.github.akolpako.jobscrawler.application.port.out.evaluation;

/** Another save of the criteria took the version number first. */
public class DuplicateCriteriaVersionException extends RuntimeException {

    public DuplicateCriteriaVersionException(int version, Throwable cause) {
        super("Criteria version " + version + " is already stored", cause);
    }

    public DuplicateCriteriaVersionException(int version) {
        super("Criteria version " + version + " is already stored");
    }
}
