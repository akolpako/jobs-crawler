package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

/** @param length characters of the saved translation; 0 for a text in the target language already */
record TranslationSavedView(String id, String sourceLanguage, String targetLanguage, int length) {}
