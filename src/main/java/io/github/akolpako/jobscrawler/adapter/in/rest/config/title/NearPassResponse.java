package io.github.akolpako.jobscrawler.adapter.in.rest.config.title;

import io.github.akolpako.jobscrawler.domain.config.NearPass;
import java.util.List;

/** A title dropped only by its fail words. */
record NearPassResponse(String id, String title, List<String> passWords, List<String> failWords) {

    static NearPassResponse from(NearPass nearPass) {
        return new NearPassResponse(nearPass.id(), nearPass.title(), nearPass.passWords(), nearPass.failWords());
    }
}
