package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.adapter.out.mongo.archive.JsonlFullArchiveWriter;
import io.github.akolpako.jobscrawler.adapter.out.mongo.archive.MongoArchiveLoader;
import io.github.akolpako.jobscrawler.adapter.out.mongo.lock.MongoCollectLock;
import io.github.akolpako.jobscrawler.adapter.out.mongo.lock.MongoEvaluateLock;
import io.github.akolpako.jobscrawler.adapter.out.mongo.lock.ShedLocks;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoAgentActivity;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoApplicationRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyLogoStore;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCriteriaRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCvFileStore;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCvFitRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCvRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoDuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoLimitResets;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoModelCallJournal;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoModelSettingsRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoPlaceRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoProviderAccessRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRefusalResets;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRequestBudget;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRuleProposalRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoRunRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoSettingsRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoSourceConfigRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoTownRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoVacancyFinder;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoVacancyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoIndexes;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoLegacyDocuments;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.MongoSchemaStore;
import io.github.akolpako.jobscrawler.adapter.out.mongo.schema.OpenRunIndex;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.MasterKeyFile;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.SecretCipher;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;

/**
 * A Mongo slice with every adapter the tests use, so all of them share one cached Spring context
 * instead of starting one each. A test adds nothing to it: another bean or property starts a new context.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@DataMongoTest
@Import({
    EmbeddedMongoConfiguration.class,
    SliceClock.class,
    StoredDocuments.class,
    MongoIndexes.class,
    OpenRunIndex.class,
    ShedLocks.class,
    MongoCollectLock.class,
    MongoEvaluateLock.class,
    MongoSchemaStore.class,
    MongoLegacyDocuments.class,
    MasterKeyFile.class,
    SecretCipher.class,
    MongoArchiveLoader.class,
    JsonlFullArchiveWriter.class,
    MongoAgentActivity.class,
    MongoApplicationRepository.class,
    MongoCompanyLogoStore.class,
    MongoCompanyRepository.class,
    MongoCriteriaRepository.class,
    MongoCvFileStore.class,
    MongoCvFitRepository.class,
    MongoCvRepository.class,
    MongoDuplicateDecisionRepository.class,
    MongoLimitResets.class,
    MongoRefusalResets.class,
    MongoModelCallJournal.class,
    MongoProviderAccessRepository.class,
    MongoModelSettingsRepository.class,
    MongoPlaceRepository.class,
    MongoRequestBudget.class,
    MongoRuleProposalRepository.class,
    MongoRunRepository.class,
    MongoSettingsRepository.class,
    MongoSourceConfigRepository.class,
    SourceNamesConfiguration.class,
    MongoTownRepository.class,
    MongoVacancyFinder.class,
    MongoVacancyRepository.class
})
public @interface MongoSliceTest {}
