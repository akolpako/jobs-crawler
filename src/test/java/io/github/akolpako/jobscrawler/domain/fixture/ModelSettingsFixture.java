package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/** AI settings that differ from the defaults in every field the fixture does not set. */
public final class ModelSettingsFixture {

    private ModelChoice choice = new ModelChoice.Auto(ModelTier.QUALITY);
    private boolean briefs = false;
    private boolean translate = true;
    private boolean cvAdvice = true;
    private ModelLimits limits = new ModelLimits(50, new BigDecimal("0.75"));
    private @Nullable Long version;

    private ModelSettingsFixture() {}

    public static ModelSettingsFixture create() {
        return new ModelSettingsFixture();
    }

    public ModelSettingsFixture withTier(ModelTier tier) {
        this.choice = new ModelChoice.Auto(tier);
        return this;
    }

    public ModelSettingsFixture withModels(String smallModel, String largeModel) {
        this.choice = new ModelChoice.Manual(smallModel, largeModel);
        return this;
    }

    public ModelSettingsFixture withBriefs(boolean briefs) {
        this.briefs = briefs;
        return this;
    }

    public ModelSettingsFixture withTranslate(boolean translate) {
        this.translate = translate;
        return this;
    }

    public ModelSettingsFixture withCvAdvice(boolean cvAdvice) {
        this.cvAdvice = cvAdvice;
        return this;
    }

    public ModelSettingsFixture withLimits(int vacanciesPerStage, String costUsd) {
        this.limits = new ModelLimits(vacanciesPerStage, new BigDecimal(costUsd));
        return this;
    }

    /** As a repository returns it; {@code null}, as before the first save, unless set. */
    public ModelSettingsFixture withVersion(long version) {
        this.version = version;
        return this;
    }

    public ModelSettings build() {
        return new ModelSettings(ProviderKind.ANTHROPIC, choice, briefs, translate, cvAdvice, limits, version);
    }
}
