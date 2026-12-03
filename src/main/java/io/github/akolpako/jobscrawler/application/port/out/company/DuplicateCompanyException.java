package io.github.akolpako.jobscrawler.application.port.out.company;

/** A company with the same name key is already stored, usually just created by another instance. */
public class DuplicateCompanyException extends RuntimeException {

    public DuplicateCompanyException(String name, Throwable cause) {
        super("A company named like '" + name + "' is already stored", cause);
    }

    public DuplicateCompanyException(String name) {
        super("A company named like '" + name + "' is already stored");
    }
}
