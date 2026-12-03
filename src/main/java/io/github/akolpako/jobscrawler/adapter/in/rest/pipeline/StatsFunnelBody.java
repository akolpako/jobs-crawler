package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

record StatsFunnelBody(int found, int passedTitle, int fetched, int passedFilters, int shortlisted, int applied) {}
