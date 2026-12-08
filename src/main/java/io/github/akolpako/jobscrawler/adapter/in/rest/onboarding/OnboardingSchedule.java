package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import org.jspecify.annotations.Nullable;

/** Whether collections start on their own, every day at 07:00 in the zone of the onboarding. */
record OnboardingSchedule(@Nullable Boolean enabled) {}
