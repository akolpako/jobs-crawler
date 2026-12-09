package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.CvFitAdviceFixture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoCvFitRepositoryTest extends CvFitRepositoryContract {

    @Autowired
    private MongoCvFitRepository repository;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected CvFitRepository repository() {
        return repository;
    }

    @Test
    void save_first_storesKeysUnderTheVacancy() {
        repository.save(CvFitAdviceFixture.create().build());

        documents
                .assertThat("cv_fits", "vacancy-1")
                .hasField("cvId", "cv-1")
                .hasField("by", "built_in")
                .hasField("language", "en")
                .hasField("keywords[0].importance", "required")
                .hasField("recommendations[0].kind", "emphasize")
                .hasField("version", 0L);
    }
}
