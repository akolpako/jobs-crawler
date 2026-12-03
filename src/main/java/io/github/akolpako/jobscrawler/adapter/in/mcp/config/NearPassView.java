package io.github.akolpako.jobscrawler.adapter.in.mcp.config;

import io.github.akolpako.jobscrawler.domain.config.NearPass;
import java.util.List;

/** A title dropped only by its fail words. */
record NearPassView(String id, String title, List<String> passWords, List<String> failWords) {

    static NearPassView from(NearPass nearPass) {
        return new NearPassView(nearPass.id(), nearPass.title(), nearPass.passWords(), nearPass.failWords());
    }
}
