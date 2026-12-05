package io.github.akolpako.jobscrawler.adapter.out.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The schemas of the tools of the answers, read from the resources as the server reads them. */
public final class Schemas {

    /** The tool of each step of the built-in evaluation. */
    public static final List<String> TOOLS = List.of("submit_filter");

    private Schemas() {}

    public static JsonNode read(String tool) {
        try (InputStream in = new ClassPathResource("model/reply/" + tool + ".json").getInputStream()) {
            return JsonMapper.builder().build().readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
