package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.model.ModelAccess;

/** What a run of the built-in evaluation works with, handed from the service to each run. */
record RunParts(ModelAccess models, BuiltInSteps steps, BuiltInJournal journal) {}
