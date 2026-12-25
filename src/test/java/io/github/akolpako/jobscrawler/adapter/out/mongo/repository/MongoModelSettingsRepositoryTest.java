package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import org.bson.Document;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import org.bson.types.Decimal128;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoModelSettingsRepositoryTest extends ModelSettingsRepositoryContract {

    @Autowired
    private MongoModelSettingsRepository repository;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected ModelSettingsRepository repository() {
        return repository;
    }

    @Test
    void save_preset_storesTheTierOfEachTask() {
        repository.save(AiSettingsFixture.create()
                .withTier(ModelTier.ECONOMY)
                .withLimits(20, "0.5")
                .build());

        documents
                .assertThat("model_settings", "model")
                .hasField("tasks.rating", new Document("choice", "preset").append("tier", "economy"))
                .hasField("tasks.company_briefs", new Document("choice", "off"))
                .hasField("evaluate", "api")
                .hasField("prepare", "api")
                .hasField("limits.vacanciesPerStage", 20)
                .hasField("limits.costUsd", Decimal128.parse("0.50"))
                .hasNoFields("provider", "mode", "tier", "smallModel", "largeModel", "briefs", "translate", "cvAdvice");
    }

    @Test
    void save_differentPerTask_storesTheModelAndTheEffortOfEach() {
        repository.save(AiSettingsFixture.differentPerTask()
                .withWorkers(StageWorker.AGENT, StageWorker.API)
                .build());

        documents
                .assertThat("model_settings", "model")
                .hasField("tasks.card_check", new Document("choice", "preset").append("tier", "economy"))
                .hasField("tasks.hard_rules", fixed("claude-haiku-5-5").append("effort", "low"))
                .hasField("tasks.translation", fixed("claude-haiku-4-5-20251001"))
                .hasField("tasks.cv_review", fixed("claude-opus-5-5").append("effort", "xhigh"))
                .hasField("evaluate", "agent")
                .hasField("prepare", "api");
    }

    private static Document fixed(String model) {
        return new Document("choice", "fixed").append("provider", "anthropic").append("model", model);
    }
}
