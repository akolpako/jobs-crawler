package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudgetContract;

class FakeRequestBudgetContractTest extends RequestBudgetContract {

    private final FakeRequestBudget budget = new FakeRequestBudget();

    @Override
    protected RequestBudget budget() {
        return budget;
    }
}
