package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** @param reapplyAfter {@code null} when nothing holds back a new application */
record ReapplyView(String id, @Nullable LocalDate reapplyAfter) {}
