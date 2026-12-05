package io.github.akolpako.jobscrawler.adapter.out.model;

/** The model answered, but not in the shape asked for; the caller may hand the answer back for a correction. */
public class MalformedReplyException extends RuntimeException {

    public MalformedReplyException(String message) {
        super(message);
    }
}
