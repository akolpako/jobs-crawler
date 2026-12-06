package io.github.akolpako.jobscrawler.domain.cv;

/** The checks of a CV: the first twelve look at the CV alone, the last three at the CV against a vacancy. */
public enum CvFindingKey {
    EXTRACTION,
    COPY_PROTECTION,
    CONTACTS,
    SECTIONS,
    DATES,
    LENGTH,
    FONTS,
    PICTURES,
    LAYOUT,
    CHARACTERS,
    FILE_SIZE,
    LANGUAGE,
    KEYWORDS,
    LANGUAGE_MATCH,
    HEADLINE
}
