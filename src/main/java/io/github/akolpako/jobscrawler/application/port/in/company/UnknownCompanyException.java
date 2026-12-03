package io.github.akolpako.jobscrawler.application.port.in.company;

/** A request names a company that is not stored. */
public class UnknownCompanyException extends RuntimeException {

    public UnknownCompanyException(String id) {
        super("Unknown company '" + id + "'");
    }
}
