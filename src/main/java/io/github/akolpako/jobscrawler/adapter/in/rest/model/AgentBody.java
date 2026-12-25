package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The agent that works with the server over MCP.
 *
 * @param lastCallAt {@code null} when no agent has ever called
 */
record AgentBody(@Nullable Instant lastCallAt) {}
