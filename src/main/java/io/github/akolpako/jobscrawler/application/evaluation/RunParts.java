package io.github.akolpako.jobscrawler.application.evaluation;

/** What a run of the built-in evaluation works with, handed from the service to each run. */
record RunParts(ModelAccess models, BuiltInSteps steps, BuiltInJournal journal) {}
