package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelLifecycle;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A model Anthropic offers a key: active, able to search the web, Claude Haiku 5.5 unless changed. */
public final class OfferedModelFixture {

    private String id = "claude-haiku-5-5";
    private String name = "Claude Haiku 5.5";
    private @Nullable String line = "haiku";
    private ModelLifecycle lifecycle = ModelLifecycle.ACTIVE;
    private @Nullable Instant createdAt = Instant.parse("2026-10-01T00:00:00Z");
    private @Nullable Boolean webSearch = true;
    private List<Effort> efforts = List.of();

    private OfferedModelFixture() {}

    public static OfferedModelFixture create() {
        return new OfferedModelFixture();
    }

    /** A model with this id and name, line {@code line}. */
    public static OfferedModelFixture of(String id, String name, String line) {
        OfferedModelFixture fixture = new OfferedModelFixture();
        fixture.id = id;
        fixture.name = name;
        fixture.line = line;
        return fixture;
    }

    public OfferedModelFixture deprecated() {
        this.lifecycle = ModelLifecycle.DEPRECATED;
        return this;
    }

    public OfferedModelFixture withWebSearch(@Nullable Boolean webSearch) {
        this.webSearch = webSearch;
        return this;
    }

    public OfferedModelFixture withCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
        return this;
    }

    public OfferedModelFixture withoutLineAndDate() {
        this.line = null;
        this.createdAt = null;
        return this;
    }

    public OfferedModelFixture withEfforts(Effort... efforts) {
        this.efforts = List.of(efforts);
        return this;
    }

    public String id() {
        return id;
    }

    public OfferedModel build() {
        return new OfferedModel(id, name, line, lifecycle, createdAt, webSearch, efforts);
    }
}
