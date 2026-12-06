package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

/** A call for recommendations started in the background; the panel follows it by reading again. */
record CvAdviceStartedBody(String runId) {}
