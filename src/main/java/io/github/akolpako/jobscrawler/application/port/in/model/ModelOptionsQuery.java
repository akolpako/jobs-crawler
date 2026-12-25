package io.github.akolpako.jobscrawler.application.port.in.model;

/** What the user can choose from for the AI tasks. */
public interface ModelOptionsQuery {

    /** Counted from the tables and the last accepted checks of the keys, without a call to a provider. */
    ModelOptions options();
}
