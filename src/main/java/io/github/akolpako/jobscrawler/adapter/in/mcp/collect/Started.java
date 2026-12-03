package io.github.akolpako.jobscrawler.adapter.in.mcp.collect;

import java.util.List;

/** @param runIds one run per source, ordered by source id */
record Started(List<String> runIds) {}
