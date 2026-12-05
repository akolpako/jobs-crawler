package io.github.akolpako.jobscrawler.adapter.out.model;

/**
 * What a provider can do, which the shared part and the run read.
 *
 * @param webSearch    whether the provider searches the web for the model; briefs need it
 * @param promptCache  whether a system block marked so is cached between calls
 * @param maxBatchText how many characters of texts one batch may carry
 */
public record ProviderCapabilities(boolean webSearch, boolean promptCache, int maxBatchText) {}
