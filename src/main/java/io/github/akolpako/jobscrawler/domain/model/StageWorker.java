package io.github.akolpako.jobscrawler.domain.model;

/** Who does the tasks of a stage. */
public enum StageWorker {
    /** The server, with the models of the settings. */
    API,
    /** The user's own agent, over MCP. */
    AGENT
}
