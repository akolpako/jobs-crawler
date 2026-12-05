package io.github.akolpako.jobscrawler.application.port.in.model;

/** What each tier and each model gives, without asking the provider. */
public interface ModelChoicesQuery {

    ModelChoices choices();
}
