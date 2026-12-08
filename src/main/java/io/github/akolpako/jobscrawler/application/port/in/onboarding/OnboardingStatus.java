package io.github.akolpako.jobscrawler.application.port.in.onboarding;

/**
 * @param needed    whether the database has no settings yet
 * @param vacancies how many vacancies the database holds already; they stay through the onboarding
 */
public record OnboardingStatus(boolean needed, long vacancies) {}
