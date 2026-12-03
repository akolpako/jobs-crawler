package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import java.util.List;

/** @param runIds one run per source, ordered by source id */
record CollectResponse(List<String> runIds) {}
