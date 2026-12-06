package io.github.akolpako.jobscrawler.domain.cv;

/** How much of the CV a parser reads as text. */
public enum ExtractionLevel {
    FULL,
    /** Pages without text, or letters that map to no character. */
    PARTIAL,
    /** A picture of a CV: nothing to read. */
    NONE
}
