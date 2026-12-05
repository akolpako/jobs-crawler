package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.ModelSettingsFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import org.bson.types.Decimal128;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, MongoModelSettingsRepository.class, StoredDocuments.class})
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
    void save_auto_storesFlatFieldsWithoutModels() {
        repository.save(ModelSettingsFixture.create()
                .withTier(ModelTier.ECONOMY)
                .withLimits(20, "0.5")
                .build());

        documents
                .assertThat("model_settings", "model")
                .hasField("provider", "anthropic")
                .hasField("mode", "auto")
                .hasField("tier", "economy")
                .hasField("limits.vacanciesPerStage", 20)
                .hasField("limits.costUsd", Decimal128.parse("0.50"))
                .hasNoFields("smallModel", "largeModel");
    }

    @Test
    void save_manual_storesModelsWithoutTier() {
        repository.save(ModelSettingsFixture.create()
                .withModels("claude-haiku-5-5", "claude-sonnet-5-5")
                .build());

        documents
                .assertThat("model_settings", "model")
                .hasField("mode", "manual")
                .hasField("smallModel", "claude-haiku-5-5")
                .hasField("largeModel", "claude-sonnet-5-5")
                .hasNoFields("tier");
    }
}
