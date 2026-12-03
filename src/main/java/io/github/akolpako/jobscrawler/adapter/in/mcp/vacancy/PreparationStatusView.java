package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import org.jspecify.annotations.Nullable;

record PreparationStatusView(
        String id, String status, @Nullable PreparationView preparation) {}
