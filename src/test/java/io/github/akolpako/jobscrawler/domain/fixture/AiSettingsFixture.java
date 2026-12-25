package io.github.akolpako.jobscrawler.domain.fixture;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;

import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelLimits;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** AI settings that differ from the defaults in every field the fixture does not set. */
public final class AiSettingsFixture {

    private static final Set<AiTask> SMALL =
            Set.of(AiTask.CARD_CHECK, AiTask.HARD_RULES, AiTask.REJECTION_CHECK, AiTask.TRANSLATION);

    private final Map<AiTask, TaskChoice> tasks = new EnumMap<>(AiTask.class);
    private final Set<AiTask> off = EnumSet.of(AiTask.COMPANY_BRIEFS);
    private StageWorker evaluate = StageWorker.API;
    private StageWorker prepare = StageWorker.API;
    private ModelLimits limits = new ModelLimits(50, new BigDecimal("0.75"));
    private @Nullable Long version;

    private AiSettingsFixture() {
        withTier(ModelTier.QUALITY);
    }

    public static AiSettingsFixture create() {
        return new AiSettingsFixture();
    }

    /**
     * Another choice for each of the eight tasks, and with it another pair of model and effort: a tier each for the
     * check of the cards, the rating and the recommendations for a vacancy, models by hand for the others.
     */
    public static AiSettingsFixture differentPerTask() {
        return create().with(AiTask.CARD_CHECK, new TaskChoice.Preset(ModelTier.ECONOMY))
                .withModel(AiTask.HARD_RULES, ModelTableFixture.HAIKU, Effort.LOW)
                .withModel(AiTask.REJECTION_CHECK, ModelTableFixture.HAIKU, Effort.HIGH)
                .with(AiTask.RATING, new TaskChoice.Preset(ModelTier.BALANCED))
                .withModel(AiTask.COMPANY_BRIEFS, ModelTableFixture.SONNET, Effort.LOW)
                .withModel(AiTask.TRANSLATION, ModelTableFixture.HAIKU_OLD, null)
                .withModel(AiTask.CV_REVIEW, ModelTableFixture.OPUS, Effort.XHIGH)
                .with(AiTask.CV_FIT, new TaskChoice.Preset(ModelTier.QUALITY));
    }

    /** Every task gets the model of the tier; the switched off ones stay off. */
    public AiSettingsFixture withTier(ModelTier tier) {
        for (AiTask task : AiTask.values()) {
            tasks.put(task, new TaskChoice.Preset(tier));
        }
        return this;
    }

    /**
     * What the older settings with two models are now: the small one for the check of the cards, the hard rules, the
     * check of their rejections and the translation, the large one for the rest, each at its default effort.
     */
    public AiSettingsFixture withModels(String smallModel, String largeModel) {
        for (AiTask task : AiTask.values()) {
            String model = SMALL.contains(task) ? smallModel : largeModel;
            tasks.put(task, new TaskChoice.Fixed(anthropic(model), ModelTableFixture.effortOf(model)));
        }
        return this;
    }

    public AiSettingsFixture withModel(AiTask task, String model, @Nullable Effort effort) {
        return with(task, new TaskChoice.Fixed(anthropic(model), effort));
    }

    /** The choice of one task, which also switches it on. */
    public AiSettingsFixture with(AiTask task, TaskChoice choice) {
        tasks.put(task, choice);
        off.remove(task);
        return this;
    }

    public AiSettingsFixture withOff(AiTask task) {
        return withSwitch(task, false);
    }

    public AiSettingsFixture withBriefs(boolean briefs) {
        return withSwitch(AiTask.COMPANY_BRIEFS, briefs);
    }

    public AiSettingsFixture withTranslate(boolean translate) {
        return withSwitch(AiTask.TRANSLATION, translate);
    }

    public AiSettingsFixture withCvAdvice(boolean cvAdvice) {
        return withSwitch(AiTask.CV_REVIEW, cvAdvice).withSwitch(AiTask.CV_FIT, cvAdvice);
    }

    /** Who evaluates and who prepares applications. */
    public AiSettingsFixture withWorkers(StageWorker evaluate, StageWorker prepare) {
        this.evaluate = evaluate;
        this.prepare = prepare;
        return this;
    }

    public AiSettingsFixture withLimits(int vacanciesPerStage, String costUsd) {
        this.limits = new ModelLimits(vacanciesPerStage, new BigDecimal(costUsd));
        return this;
    }

    /** As a repository returns it; {@code null}, as before the first save, unless set. */
    public AiSettingsFixture withVersion(long version) {
        this.version = version;
        return this;
    }

    public AiSettings build() {
        Map<AiTask, TaskChoice> chosen = new EnumMap<>(tasks);
        off.forEach(task -> chosen.put(task, new TaskChoice.Off()));
        return new AiSettings(chosen, evaluate, prepare, limits, version);
    }

    private AiSettingsFixture withSwitch(AiTask task, boolean on) {
        if (on) {
            off.remove(task);
        } else {
            off.add(task);
        }
        return this;
    }
}
