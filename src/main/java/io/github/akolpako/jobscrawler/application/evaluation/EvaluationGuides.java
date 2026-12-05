package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationGuideQuery;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** The guides of the evaluation stages, kept as resources of the server and read once. */
public class EvaluationGuides implements EvaluationGuideQuery {

    private static final String SEPARATOR = "\n\n";

    private final Map<GuidePart, String> parts;

    public EvaluationGuides() {
        Map<GuidePart, String> read = new EnumMap<>(GuidePart.class);
        for (GuidePart part : GuidePart.values()) {
            read.put(part, read(part));
        }
        this.parts = Map.copyOf(read);
    }

    @Override
    public String guide(EvaluationStage stage) {
        return GuidePart.of(stage).stream()
                .map(parts::get)
                .collect(Collectors.joining(SEPARATOR, DATA_NOT_INSTRUCTIONS + SEPARATOR, ""));
    }

    @Override
    public String part(GuidePart part) {
        return DATA_NOT_INSTRUCTIONS + SEPARATOR + parts.get(part);
    }

    private static String read(GuidePart part) {
        String resource = "/guides/" + part.name().toLowerCase(Locale.ROOT) + ".md";
        try (InputStream in = Objects.requireNonNull(
                EvaluationGuides.class.getResourceAsStream(resource), resource + " is in the jar")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
