package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

/** A link of a logo that failed for a while only, and how many times it was tried. */
record RefusedLinkView(String link, String reason, int attempts) {}
