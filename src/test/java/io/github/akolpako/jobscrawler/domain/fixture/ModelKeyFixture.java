package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.OfferedModels;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import java.util.Arrays;
import org.jspecify.annotations.Nullable;

/** An invented key of Anthropic, never checked, ending in {@code AbCd}. */
public final class ModelKeyFixture {

    public static final String KEY = "sk-test-0000000000000000AbCd";
    public static final Instant SAVED_AT = Instant.parse("2026-12-05T09:00:00Z");

    private ProviderKind provider = ProviderKind.ANTHROPIC;
    private String key = KEY;
    private Instant savedAt = SAVED_AT;
    private @Nullable KeyCheck check;
    private @Nullable OfferedModels offered;
    private @Nullable Long version;

    private ModelKeyFixture() {}

    public static ModelKeyFixture create() {
        return new ModelKeyFixture();
    }

    public ModelKeyFixture withProvider(ProviderKind provider) {
        this.provider = provider;
        return this;
    }

    public ModelKeyFixture withKey(String key) {
        this.key = key;
        return this;
    }

    public ModelKeyFixture withSavedAt(Instant savedAt) {
        this.savedAt = savedAt;
        return this;
    }

    public ModelKeyFixture withCheck(Instant at, KeyCheckOutcome outcome) {
        this.check = new KeyCheck(at, outcome);
        return this;
    }

    /** The models of an accepted check at {@code at}. */
    public ModelKeyFixture withOffered(Instant at, OfferedModelFixture... models) {
        this.offered = new OfferedModels(
                at, Arrays.stream(models).map(OfferedModelFixture::build).toList());
        return this;
    }

    /** As a repository returns it; {@code null}, as before the first save, unless set. */
    public ModelKeyFixture withVersion(long version) {
        this.version = version;
        return this;
    }

    public ModelKey build() {
        return new ModelKey(provider, ProviderAccess.of(new ApiKey(key)), savedAt, check, offered, version);
    }
}
