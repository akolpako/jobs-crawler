package io.github.akolpako.jobscrawler.application.port.in.model;

/** What the built-in evaluation spent lately, for the AI settings. */
public interface ModelUsageQuery {

    int MAX_DAYS = 366;

    /**
     * The runs of the built-in evaluation that started in the last {@code days} days, with their cost together.
     *
     * @throws io.github.akolpako.jobscrawler.domain.shared.InvalidValueException when {@code days} is not from 1 to
     *     {@value #MAX_DAYS}
     */
    ModelSpending usage(int days);
}
