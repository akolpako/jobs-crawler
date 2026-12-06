package io.github.akolpako.jobscrawler.domain.cv;

/** The ways a CV writes the ends of a period. */
public enum CvDateFormat {
    /** {@code 03/2021} or {@code 03.2021}. */
    MONTH_NUMBER,
    /** {@code March 2021}, {@code März 2021}, {@code mars 2021}. */
    MONTH_NAME,
    /** {@code 2021}. */
    YEAR
}
