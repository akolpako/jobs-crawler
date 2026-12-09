package io.github.akolpako.jobscrawler.domain.cv.advice;

/** Who wrote recommendations on the CV. */
public enum AdviceAuthor {
    /** The server's own call of the model of the AI settings. */
    BUILT_IN,
    /** The agent of the skill, through MCP. */
    AGENT
}
