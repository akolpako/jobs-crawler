package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.collect.AnswerLog;
import io.github.akolpako.jobscrawler.application.port.out.collect.SiteAnswer;
import java.util.ArrayList;
import java.util.List;

/** Keeps every answer a session of a source reports. */
public final class FakeAnswerLog implements AnswerLog {

    private final List<SiteAnswer> answers = new ArrayList<>();

    @Override
    public void answered(SiteAnswer answer) {
        answers.add(answer);
    }

    /** The answers reported so far, in order. */
    public List<SiteAnswer> answers() {
        return List.copyOf(answers);
    }
}
