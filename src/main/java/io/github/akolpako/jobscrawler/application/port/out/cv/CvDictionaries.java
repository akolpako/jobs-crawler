package io.github.akolpako.jobscrawler.application.port.out.cv;

import io.github.akolpako.jobscrawler.domain.cv.SectionDictionary;

/** The dictionaries the checks of a CV read, written by the team and shipped with the server. */
public interface CvDictionaries {

    SectionDictionary sections();
}
