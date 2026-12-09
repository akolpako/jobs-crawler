package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.CvExtractFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MongoSliceTest
class MongoCvRepositoryTest extends CvRepositoryContract {

    @Autowired
    private MongoCvRepository repository;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected CvRepository repository() {
        return repository;
    }

    @Test
    void save_pdf_storesOneDocumentUnderFixedId() {
        repository.save(CvFixture.create()
                .withExtract(CvExtractFixture.create()
                        .withPages(2, List.of(2))
                        .withHeader("Alex Example")
                        .build())
                .build());

        documents
                .assertThat("cv", "cv")
                .hasField("cvId", "cv-1")
                .hasField("format", "pdf")
                .hasField("extract.pages", 2)
                .hasField("extract.pagesWithoutText", List.of(2))
                .hasField("extract.header", "Alex Example")
                .hasField("extract.fonts[0].name", "Helvetica")
                .hasField("extract.language", "en")
                .hasField("version", 0L);
    }

    @Test
    void save_docx_storesNoPages() {
        repository.save(CvFixture.create().asDocx().build());

        documents.assertThat("cv", "cv").hasField("format", "docx").hasNoFields("extract.pages");
    }
}
