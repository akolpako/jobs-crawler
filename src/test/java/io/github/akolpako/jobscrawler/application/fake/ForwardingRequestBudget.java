package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import java.time.LocalDate;

public abstract class ForwardingRequestBudget implements RequestBudget {

    private final RequestBudget delegate;

    protected ForwardingRequestBudget(RequestBudget delegate) {
        this.delegate = delegate;
    }

    @Override
    public int reserve(String source, LocalDate day, int wanted, int limit) {
        return delegate.reserve(source, day, wanted, limit);
    }

    @Override
    public void giveBack(String source, LocalDate day, int unused) {
        delegate.giveBack(source, day, unused);
    }

    @Override
    public int reserved(String source, LocalDate day) {
        return delegate.reserved(source, day);
    }

    @Override
    public void clear(String source, LocalDate day) {
        delegate.clear(source, day);
    }
}
