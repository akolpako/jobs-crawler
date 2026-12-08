package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** The words of the title filter; a list the body omits is empty. */
record OnboardingTitleRules(
        @Nullable List<String> pass, @Nullable List<String> fail) {}
