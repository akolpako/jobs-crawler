package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;

record MinusQuoteBody(int n, String quote) {

    static MinusQuoteBody from(MinusQuote quote) {
        return new MinusQuoteBody(quote.n(), quote.quote());
    }
}
