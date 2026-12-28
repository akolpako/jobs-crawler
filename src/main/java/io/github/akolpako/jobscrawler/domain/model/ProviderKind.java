package io.github.akolpako.jobscrawler.domain.model;

import java.util.Locale;

/** The service whose model evaluates vacancies. */
public enum ProviderKind {
    ANTHROPIC("Anthropic"),
    OPENAI("OpenAI"),
    GEMINI("Google Gemini");

    private final String display;

    ProviderKind(String display) {
        this.display = display;
    }

    /** The lower-case key clients send and see: {@code anthropic}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The name of the service, the same in every language: {@code Anthropic}. */
    public String display() {
        return display;
    }
}
