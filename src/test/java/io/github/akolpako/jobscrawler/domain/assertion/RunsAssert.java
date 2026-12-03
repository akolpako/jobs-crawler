package io.github.akolpako.jobscrawler.domain.assertion;

import io.github.akolpako.jobscrawler.domain.run.Run;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.assertj.core.api.AbstractIterableAssert;

public final class RunsAssert extends AbstractIterableAssert<RunsAssert, Collection<Run>, Run, RunAssert> {

    private RunsAssert(Collection<Run> actual) {
        super(actual, RunsAssert.class);
    }

    public static RunsAssert assertThat(Collection<Run> actual) {
        return new RunsAssert(actual);
    }

    @Override
    protected RunAssert toAssert(Run value, String description) {
        return RunAssert.assertThat(value).as(description);
    }

    @Override
    protected RunsAssert newAbstractIterableAssert(Iterable<? extends Run> iterable) {
        List<Run> runs = new ArrayList<>();
        iterable.forEach(runs::add);
        return assertThat(runs);
    }
}
