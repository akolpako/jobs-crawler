package io.github.akolpako.jobscrawler.domain.model;

/** How much a model thinks and writes before it answers, from the least to the most. A model takes some of these. */
public enum Effort {
    NONE,
    MINIMAL,
    LOW,
    MEDIUM,
    HIGH,
    XHIGH,
    MAX
}
