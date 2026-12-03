package io.github.akolpako.jobscrawler.application.port.in.review;

/**
 * The review: the evaluated vacancies waiting for the user's decision, by list. It is a query, nothing is
 * stored.
 */
public interface ReviewUseCase {

    Review review();
}
