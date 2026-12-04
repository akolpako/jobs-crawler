package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepositoryContract;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateWords;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoOperations;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, MongoSettingsRepository.class, StoredDocuments.class})
class MongoSettingsRepositoryTest extends SettingsRepositoryContract {

    @Autowired
    private MongoSettingsRepository repository;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected SettingsRepository repository() {
        return repository;
    }

    @Test
    void save_twice_keepsOneDocument() {
        Settings saved = repository.save(
                SettingsFixture.create().withTitleRules(TitleRules.empty()).build());

        repository.save(SettingsFixture.create().withReevaluateDays(90).build().withVersion(saved.version()));

        assertThat(mongo.findAll(SettingsDocument.class))
                .singleElement()
                .extracting(document -> document.toDomain().reevaluateDays())
                .isEqualTo(90);
    }

    @Test
    void save_dedupWords_readsThemBack() {
        DuplicateWords words = new DuplicateWords(List.of("senior", "lead"), List.of("Job ID"));

        repository.save(SettingsFixture.create().withDedupWords(words).build());

        assertThat(repository.find()).get().extracting(Settings::dedupWords).isEqualTo(words);
    }

    @Test
    void find_storedBeforeSuffixesAndReevaluation_readsDefaults() {
        mongo.insert(
                new Document("_id", "settings")
                        .append(
                                "titleRules",
                                new Document("pass", List.of("java"))
                                        .append("fail", List.of())
                                        .append("overrides", List.of())),
                SettingsDocument.COLLECTION);

        assertThat(repository.find())
                .contains(SettingsFixture.create()
                        .withTitleRules(new TitleRules(List.of("java"), List.of(), List.of()))
                        .withCompanySuffixes("AG", "SA", "GmbH", "Ltd", "Inc", "(Schweiz)")
                        .withReevaluateDays(60)
                        .withSchedule(Schedule.DEFAULT)
                        .build());
    }

    @Test
    void save_storedWithRejectReasons_dropsTheList() {
        mongo.insert(
                new Document("_id", "settings")
                        .append(
                                "titleRules",
                                new Document("pass", List.of("java"))
                                        .append("fail", List.of())
                                        .append("overrides", List.of()))
                        .append("rejectReasons", List.of(new Document("key", "salary").append("label", "Salary")))
                        .append("version", 3L),
                SettingsDocument.COLLECTION);
        Settings stored = repository.find().orElseThrow();

        repository.save(stored);

        documents.assertThat(SettingsDocument.COLLECTION, "settings").hasNoFields("rejectReasons");
    }

    @Test
    void find_storedBeforeLanguage_readsEnglish() {
        mongo.insert(
                new Document("_id", "settings")
                        .append(
                                "titleRules",
                                new Document("pass", List.of("java"))
                                        .append("fail", List.of())
                                        .append("overrides", List.of())),
                SettingsDocument.COLLECTION);

        assertThat(repository.find()).get().extracting(Settings::language).isEqualTo(MainLanguage.EN);
    }

    @Test
    void find_unknownLanguageStored_throwsIllegalState() {
        mongo.insert(storedSettings().append("language", "fr"), SettingsDocument.COLLECTION);

        assertThatThrownBy(() -> repository.find())
                .isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("Unknown language 'fr', use one of: en, ru, de")
                .hasCauseInstanceOf(InvalidValueException.class);
    }

    @Test
    void find_unknownZoneStored_throwsIllegalState() {
        mongo.insert(
                storedSettings()
                        .append(
                                "schedule",
                                new Document("enabled", false)
                                        .append("cron", "0 0 7 * * *")
                                        .append("zone", "Bern/Mars")),
                SettingsDocument.COLLECTION);

        assertThatThrownBy(() -> repository.find())
                .isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("Unknown time zone 'Bern/Mars'")
                .hasCauseInstanceOf(InvalidValueException.class);
    }

    @Test
    void save_language_writesItsKey() {
        repository.save(SettingsFixture.create().withLanguage(MainLanguage.DE).build());

        documents.assertThat(SettingsDocument.COLLECTION, "settings").hasField("language", "de");
    }

    private static Document storedSettings() {
        return new Document("_id", "settings")
                .append(
                        "titleRules",
                        new Document("pass", List.of("java"))
                                .append("fail", List.of())
                                .append("overrides", List.of()));
    }
}
