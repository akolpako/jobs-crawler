package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;

record MinusQuoteView(int n, String quote) {

    static MinusQuoteView from(MinusQuote quote) {
        return new MinusQuoteView(quote.n(), quote.quote());
    }
}
