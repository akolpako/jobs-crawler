package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

/** @param length characters of the saved translation; 0 for a text in English */
record TranslationSavedView(String id, String sourceLanguage, int length) {}
