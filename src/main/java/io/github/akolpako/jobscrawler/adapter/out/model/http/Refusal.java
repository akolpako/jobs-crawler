package io.github.akolpako.jobscrawler.adapter.out.model.http;

import org.springframework.http.HttpHeaders;
import tools.jackson.databind.JsonNode;

/**
 * An answer of a provider other than a success.
 *
 * @param path what was asked
 * @param body an empty object when the provider sent something that is not JSON
 */
public record Refusal(String path, int status, HttpHeaders headers, JsonNode body) {}
