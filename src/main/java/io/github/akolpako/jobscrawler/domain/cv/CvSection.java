package io.github.akolpako.jobscrawler.domain.cv;

import java.util.Set;

/** The standard sections a parser looks for by their headings. */
public enum CvSection {
    EXPERIENCE,
    EDUCATION,
    SKILLS,
    SUMMARY,
    LANGUAGES,
    CERTIFICATIONS;

    /** Without these a parser files most of the CV nowhere. */
    public static final Set<CvSection> REQUIRED = Set.of(EXPERIENCE, EDUCATION, SKILLS);
}
