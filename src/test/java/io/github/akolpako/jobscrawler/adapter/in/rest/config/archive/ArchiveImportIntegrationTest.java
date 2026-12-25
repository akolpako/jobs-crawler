package io.github.akolpako.jobscrawler.adapter.in.rest.config.archive;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.config.Schedule;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.stream.Collectors;
import org.bson.Document;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedMongoConfiguration.class)
class ArchiveImportIntegrationTest {

    private static final MediaType ZIP = MediaType.parseMediaType("application/zip");
    private static final Instant CRITERIA_SAVED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final String MANIFEST = "manifest.json";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private MigrateSchemaUseCase migrate;

    @Autowired
    private SettingsRepository settings;

    @Autowired
    private CriteriaRepository criteria;

    @Autowired
    private CompanyRepository companies;

    @Autowired
    private VacancyRepository vacancies;

    @Autowired
    private PlaceRepository places;

    @Autowired
    private RunRepository runs;

    @Autowired
    private SourceConfigRepository sources;

    @Autowired
    private ApplicationRepository applications;

    @Autowired
    private ConfigureUseCase configure;

    @Autowired
    private ModelSettingsRepository modelSettings;

    @Autowired
    private ProviderAccessRepository modelKeys;

    private Vacancy vacancy;
    private Run running;

    @BeforeEach
    void storeDatabaseOfCurrentSchema() {
        migrate.migrate();
        settings.save(SettingsFixture.create().build());
        criteria.insert(CriteriaFixture.create().firstVersion(CRITERIA_SAVED_AT));
        Company company = companies.insert(
                CompanyFixture.create().unsaved().withName("Example Post").build());
        vacancy = store(vacancies, VacancyFixture.create().withCompany(company.id(), "Example Post"));
        places.insert(PlaceFixture.country().unsaved().build());
        running = runs.insert(RunFixture.collect().build());
    }

    @Test
    void importArchive_fullIntoCleanDatabase_storesAsManyDocumentsAsManifestCounts() throws IOException {
        configure.addMissingSources();
        byte[] archive = exportFull();
        deleteEveryDocument();

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk();

        assertThat(storedCounts(archive))
                .isEqualTo(manifestCounts(archive))
                .containsEntry("vacancies", 1L)
                .containsEntry("places", 1L)
                .containsEntry("companies", 1L);
    }

    @Test
    void importArchive_fullIntoCleanDatabase_answersCountsOfManifest() throws IOException {
        byte[] archive = exportFull();
        deleteEveryDocument();

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.written")
                .convertTo(Map.class)
                .isEqualTo(intCounts(archive));
    }

    @Test
    void importArchive_fullIntoCleanDatabase_readsDocumentsBack() throws IOException {
        Vacancy exported = vacancies.findById(vacancy.id()).orElseThrow();
        byte[] archive = exportFull();
        deleteEveryDocument();

        mvc.post().uri("/api/import").contentType(ZIP).content(archive).exchange();

        assertThat(vacancies.findById(vacancy.id())).get(VacancyAssert.VACANCY).hasSameStateAs(exported);
        assertThat(settings.find()).isPresent();
        assertThat(criteria.findActive()).isPresent();
    }

    @Test
    void importArchive_fullWithRunningCollectRun_failsIt() throws IOException {
        byte[] archive = exportFull();

        mvc.post().uri("/api/import").contentType(ZIP).content(archive).exchange();

        assertThat(runs.findById(running.id()))
                .get(RunAssert.RUN)
                .hasFailedWith("The server stopped while the run was in progress");
    }

    @Test
    void importArchive_fullWithoutOneSource_showsItSwitchedOffAtOnce() {
        sources.save(SourceConfigFixture.create().withId("jobsch").build());
        configure.addMissingSources();
        sources.delete(sources.findById("tecnoempleo").orElseThrow());
        byte[] archive = exportFull();

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk();

        MvcTestResult listed = mvc.get().uri("/api/sources").exchange();
        assertThat(listed)
                .bodyJson()
                .extractingPath("$[?(@.id == 'tecnoempleo')].enabled")
                .isEqualTo(List.of(false));
        assertThat(listed)
                .bodyJson()
                .extractingPath("$[?(@.id == 'jobsch')].enabled")
                .isEqualTo(List.of(true));
    }

    @Test
    void importArchive_fullOverOtherData_dropsWhatArchiveLacks() throws IOException {
        byte[] archive = exportFull();
        Vacancy later =
                store(vacancies, VacancyFixture.create().withId("vacancy-2").withExternalId("later"));

        mvc.post().uri("/api/import").contentType(ZIP).content(archive).exchange();

        assertThat(vacancies.findById(later.id())).isEmpty();
    }

    @Test
    void importArchive_fullWithASpellingThatGetsNoPlace_keepsTheDecisionOfTheUser() throws IOException {
        PlaceAlias decided = places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Opportunity")
                .noPlace()
                .build());
        byte[] archive = exportFull();
        deleteEveryDocument();

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk();

        assertThat(places.findAlias("opportunity")).contains(decided);
    }

    @Test
    void importArchive_fullOfOlderSchema_runsStepsFromIt() throws IOException {
        byte[] archive = ofSchema4WithoutPlaceKeys(exportFull());
        deleteEveryDocument();

        mvc.post().uri("/api/import").contentType(ZIP).content(archive).exchange();

        assertThat(mongo.findById(vacancy.id(), Document.class, "vacancies")).containsEntry("placeKey", "bern");
        assertThat(mongo.findById("schema", Document.class, "schema")).containsEntry("schemaVersion", 17);
    }

    @Test
    void importArchive_fullOfSchema13_returnsTheCountryOnACityToWaiting() throws IOException {
        Place switzerland = places.findAll().getFirst();
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Balzers")
                .resolved(switzerland.id())
                .build());
        Vacancy abroad = store(
                vacancies,
                VacancyFixture.create()
                        .withId("vacancy-balzers")
                        .withExternalId("balzers")
                        .withCity("Balzers")
                        .withPlaceIds(switzerland.id()));
        byte[] archive = ofSchema13(exportFull());
        deleteEveryDocument();

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk();

        assertThat(places.findAlias("balzers"))
                .get()
                .extracting(PlaceAlias::state)
                .isEqualTo(new AliasState.Pending());
        assertThat(vacancies.findById(abroad.id())).get(VacancyAssert.VACANCY).hasPlaces();
    }

    @Test
    void importArchive_fullOfSchema8_givesApplicationsTheirVersion() throws IOException {
        Application application = applications.insert(
                ApplicationFixture.create().withVacancyId(vacancy.id()).build());
        byte[] archive = ofSchema8WithoutApplicationVersions(exportFull());
        deleteEveryDocument();

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk();

        assertThat(mongo.findById(application.id(), Document.class, "applications"))
                .containsEntry("version", 0L);
        assertThat(mongo.findById("schema", Document.class, "schema")).containsEntry("schemaVersion", 17);
    }

    @Test
    void importArchive_fullCutOffBeforeManifest_isRefusedAndKeepsDatabase() throws IOException {
        SequencedMap<String, String> files = ZipFiles.unzip(exportFull());
        files.remove(MANIFEST);
        deleteEveryDocument();

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(ZipFiles.zip(files)))
                .hasStatus4xxClientError();

        assertThat(mongo.getCollectionNames()).noneMatch(name -> name.startsWith("import_"));
    }

    @Test
    void preview_full_writesNothing() throws IOException {
        byte[] archive = exportFull();
        deleteEveryDocument();

        assertThat(mvc.post().uri("/api/import/preview").contentType(ZIP).content(archive))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.scope")
                .isEqualTo("full");

        assertThat(storedCounts(archive))
                .allSatisfy((collection, count) -> assertThat(count).isZero());
    }

    @ParameterizedTest
    @ValueSource(strings = {"config", "full"})
    void preview_sourceAndScheduleOnInArchiveOnly_namesThemAndWritesNothing(String scope) {
        SourceConfig on = sources.save(SourceConfigFixture.create().build());
        byte[] archive = export(scope);
        SourceConfig off = sources.save(on.withEnabled(false));
        switchScheduleOff();

        MvcTestResult result = mvc.post()
                .uri("/api/import/preview")
                .contentType(ZIP)
                .content(archive)
                .exchange();

        assertThat(result).bodyJson().extractingPath("$.switchedOnSources").isEqualTo(List.of("jobsch"));
        assertThat(result).bodyJson().extractingPath("$.scheduleEnabled").isEqualTo(true);
        assertThat(sources.findById("jobsch")).contains(off);
        assertThat(settings.find())
                .get()
                .extracting(stored -> stored.schedule().enabled())
                .isEqualTo(false);
    }

    @Test
    void preview_fullOfOlderSchemaWithoutSettings_hasScheduleOff() throws IOException {
        byte[] archive = ofSchema4WithoutSettings(exportFull());

        assertThat(mvc.post().uri("/api/import/preview").contentType(ZIP).content(archive))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.scheduleEnabled")
                .isEqualTo(false);
    }

    @Test
    void importArchive_config_keepsVacanciesAndAddsCriteriaVersion() throws IOException {
        byte[] archive = mvc.get()
                .uri("/api/export?scope=config")
                .exchange()
                .getResponse()
                .getContentAsByteArray();

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.scope")
                .isEqualTo("config");

        assertThat(vacancies.findById(vacancy.id())).isPresent();
        assertThat(criteria.findAll()).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"full", "config"})
    void export_storedModelSettingsAndKey_leavesThemOut(String scope) throws IOException {
        storeModelSettingsAndKey();

        SequencedMap<String, String> files = ZipFiles.unzip(mvc.get()
                .uri("/api/export?scope=" + scope)
                .exchange()
                .getResponse()
                .getContentAsByteArray());

        assertThat(files).doesNotContainKeys("model_settings.jsonl", "model_keys.jsonl");
        assertThat(files.values()).noneMatch(content -> content.contains(ModelKeyFixture.KEY));
    }

    @ParameterizedTest
    @ValueSource(strings = {"full", "config"})
    void importArchive_storedModelSettingsAndKey_keepsThem(String scope) {
        byte[] archive = mvc.get()
                .uri("/api/export?scope=" + scope)
                .exchange()
                .getResponse()
                .getContentAsByteArray();
        AiSettings stored = storeModelSettingsAndKey();

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk();

        assertThat(modelSettings.find()).contains(stored);
        assertThat(modelKeys.find(ProviderKind.ANTHROPIC))
                .get()
                .extracting(ModelKey::access)
                .isEqualTo(ProviderAccess.of(new ApiKey(ModelKeyFixture.KEY)));
    }

    @Test
    void importArchive_fullOfSchema13OverAKeyJustEntered_givesItsUserNoPlan() throws IOException {
        modelKeys.save(ModelKeyFixture.create().build());
        byte[] archive = ofSchema13(exportFull());

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk();

        assertThat(modelSettings.find()).isEmpty();
        assertThat(modelKeys.find(ProviderKind.ANTHROPIC))
                .contains(ModelKeyFixture.create().withVersion(0L).build());
    }

    @Test
    void importArchive_fullOfSchema13OverAPlan_keepsIt() throws IOException {
        modelKeys.save(ModelKeyFixture.create().build());
        AiSettings plan =
                modelSettings.save(AiSettingsFixture.differentPerTask().build());
        byte[] archive = ofSchema13(exportFull());

        assertThat(mvc.post().uri("/api/import").contentType(ZIP).content(archive))
                .hasStatusOk();

        assertThat(modelSettings.find()).contains(plan);
    }

    private AiSettings storeModelSettingsAndKey() {
        modelKeys.save(ModelKeyFixture.create().build());
        return modelSettings.save(AiSettingsFixture.create()
                .withModels("claude-haiku-5-5", "claude-opus-5-5")
                .build());
    }

    private byte[] exportFull() {
        return export("full");
    }

    private byte[] export(String scope) {
        MvcTestResult result = mvc.get().uri("/api/export?scope=" + scope).exchange();
        return result.getResponse().getContentAsByteArray();
    }

    private void switchScheduleOff() {
        settings.save(SettingsFixture.create()
                .withSchedule(Schedule.DEFAULT)
                .withVersion(settings.find().orElseThrow().version())
                .build());
    }

    private static byte[] ofSchema4WithoutSettings(byte[] archive) throws IOException {
        SequencedMap<String, String> files = ZipFiles.unzip(archive);
        files.remove("settings.jsonl");
        files.put(
                MANIFEST,
                files.get(MANIFEST)
                        .replace("\"schemaVersion\": 17", "\"schemaVersion\": 4")
                        .replace("\"settings\": 1", "\"settings\": 0"));
        return ZipFiles.zip(files);
    }

    private void deleteEveryDocument() {
        mongo.getCollectionNames()
                .forEach(collection -> mongo.getCollection(collection).deleteMany(new Document()));
    }

    private Map<String, Long> storedCounts(byte[] archive) throws IOException {
        return manifestCounts(archive).keySet().stream()
                .collect(Collectors.toMap(
                        name -> name, name -> mongo.getCollection(name).countDocuments()));
    }

    private static Map<String, Long> manifestCounts(byte[] archive) throws IOException {
        Document counts = Document.parse(ZipFiles.unzip(archive).get(MANIFEST)).get("counts", Document.class);
        Map<String, Long> longs = new LinkedHashMap<>();
        counts.forEach((collection, count) -> longs.put(collection, ((Number) count).longValue()));
        return longs;
    }

    private static Map<String, Object> intCounts(byte[] archive) throws IOException {
        return Document.parse(ZipFiles.unzip(archive).get(MANIFEST)).get("counts", Document.class);
    }

    private static byte[] ofSchema8WithoutApplicationVersions(byte[] archive) throws IOException {
        SequencedMap<String, String> files = ZipFiles.unzip(archive);
        Document application = Document.parse(files.get("applications.jsonl").strip());
        application.remove("version");
        files.put(
                "applications.jsonl",
                application.toJson(JsonWriterSettings.builder()
                                .outputMode(JsonMode.EXTENDED)
                                .build()) + "\n");
        files.put(MANIFEST, files.get(MANIFEST).replace("\"schemaVersion\": 17", "\"schemaVersion\": 8"));
        return ZipFiles.zip(files);
    }

    private static byte[] ofSchema13(byte[] archive) throws IOException {
        SequencedMap<String, String> files = ZipFiles.unzip(archive);
        files.put(MANIFEST, files.get(MANIFEST).replace("\"schemaVersion\": 17", "\"schemaVersion\": 13"));
        return ZipFiles.zip(files);
    }

    private static byte[] ofSchema4WithoutPlaceKeys(byte[] archive) throws IOException {
        SequencedMap<String, String> files = ZipFiles.unzip(archive);
        Document vacancy = Document.parse(files.get("vacancies.jsonl").strip());
        vacancy.remove("placeKey");
        files.put(
                "vacancies.jsonl",
                vacancy.toJson(JsonWriterSettings.builder()
                                .outputMode(JsonMode.EXTENDED)
                                .build()) + "\n");
        files.put(MANIFEST, files.get(MANIFEST).replace("\"schemaVersion\": 17", "\"schemaVersion\": 4"));
        return ZipFiles.zip(files);
    }
}
