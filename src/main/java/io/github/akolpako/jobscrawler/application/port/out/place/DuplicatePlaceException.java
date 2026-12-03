package io.github.akolpako.jobscrawler.application.port.out.place;

/**
 * A place with the same code, or with the same name under the same parent, is already stored, usually just made by
 * another instance or agent.
 */
public class DuplicatePlaceException extends RuntimeException {

    public DuplicatePlaceException(String name, Throwable cause) {
        super("A place like '" + name + "' is already stored", cause);
    }

    public DuplicatePlaceException(String name) {
        super("A place like '" + name + "' is already stored");
    }
}
