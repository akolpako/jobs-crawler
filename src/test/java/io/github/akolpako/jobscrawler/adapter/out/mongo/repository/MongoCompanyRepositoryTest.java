package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.mongo.CompanyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.MongoSliceTest;
import io.github.akolpako.jobscrawler.adapter.out.mongo.StoredDocuments;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepositoryContract;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.Company.Brief;
import io.github.akolpako.jobscrawler.domain.company.Company.Briefs;
import io.github.akolpako.jobscrawler.domain.company.Company.RedFlag;
import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.company.CompanyLogo;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Date;
import java.util.List;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoOperations;

@MongoSliceTest
class MongoCompanyRepositoryTest extends CompanyRepositoryContract {

    @Autowired
    private MongoCompanyRepository repository;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected CompanyRepository repository() {
        return repository;
    }

    private static final String SUGGESTIONS = "<div>Example AG news</div>";

    @Test
    void insert_logoStored_storesTheStateWithoutThePicture() {
        Company stored = repository.insert(CompanyFixture.create()
                .unsaved()
                .withLogoStored("https://media.jobs.ch/images/1", Instant.parse("2026-11-20T08:00:00Z"))
                .build());

        documents
                .assertThat(CompanyDocument.COLLECTION, stored.id())
                .hasField(
                        "logo",
                        new Document("state", "stored")
                                .append("link", "https://media.jobs.ch/images/1")
                                .append("at", Date.from(Instant.parse("2026-11-20T08:00:00Z"))));
    }

    @Test
    void findById_documentWithoutLogo_readsNoLogo() {
        Company stored = repository.insert(CompanyFixture.create().unsaved().build());

        assertThat(repository.findById(stored.id()))
                .get()
                .extracting(Company::logo)
                .isEqualTo(CompanyLogo.NONE);
    }

    @Test
    void insert_briefs_storedAsShortAndFull() {
        Company stored = repository.insert(CompanyFixture.create()
                .unsaved()
                .withBrief(new Briefs(new Brief("## Summary", LocalDate.of(2026, 11, 13)), null))
                .build());

        documents
                .assertThat(CompanyDocument.COLLECTION, stored.id())
                .hasField(
                        "brief",
                        new Document("short", new Document("text", "## Summary").append("checkedAt", "2026-11-13")));
    }

    @Test
    void insert_briefWithSources_storesThePages() {
        Company stored = repository.insert(CompanyFixture.create()
                .unsaved()
                .withBrief(new Briefs(
                        new Brief(
                                "## Summary",
                                LocalDate.of(2026, 11, 13),
                                List.of(new WebPage("https://example.com/news", "News"))),
                        null))
                .build());

        documents
                .assertThat(CompanyDocument.COLLECTION, stored.id())
                .hasField("brief.short.sources[0].url", "https://example.com/news")
                .hasField("brief.short.sources[0].title", "News");
    }

    @Test
    void findById_briefStoredWithoutSources_readsNone() {
        mongo.insert(
                new Document("_id", new ObjectId("0123456789abcdef01234567"))
                        .append("name", "Example AG")
                        .append(
                                "brief",
                                new Document(
                                        "short", new Document("text", "## Summary").append("checkedAt", "2026-11-13"))),
                CompanyDocument.COLLECTION);

        assertThat(repository.findById("0123456789abcdef01234567"))
                .get()
                .extracting(Company::brief)
                .isEqualTo(new Briefs(new Brief("## Summary", LocalDate.of(2026, 11, 13)), null));
    }

    @Test
    void insert_briefWithSearchSuggestions_storesThemAsReceived() {
        Company stored = repository.insert(CompanyFixture.create()
                .unsaved()
                .withBrief(new Briefs(
                        new Brief("## Summary", LocalDate.of(2026, 11, 13), List.of(), List.of(SUGGESTIONS)), null))
                .build());

        documents
                .assertThat(CompanyDocument.COLLECTION, stored.id())
                .hasField("brief.short.searchSuggestions[0]", SUGGESTIONS);
        assertThat(repository.findById(stored.id()))
                .get()
                .extracting(company -> company.brief().shortBrief().searchSuggestions())
                .isEqualTo(List.of(SUGGESTIONS));
    }

    @Test
    void insert_redFlag_storesMonthAsString() {
        Company stored = repository.insert(CompanyFixture.create()
                .unsaved()
                .withRedFlags(new RedFlag("200 layoffs", "https://news.example.com", YearMonth.of(2026, 3)))
                .build());

        documents
                .assertThat(CompanyDocument.COLLECTION, stored.id())
                .hasField("redFlags[0].date", "2026-03")
                .hasNoFields("redFlags[1]");
    }

    @Test
    void insert_interviewStyle_storedAsLowerCaseKey() {
        Company stored = repository.insert(Company.named("Example AG"));

        documents.assertThat(CompanyDocument.COLLECTION, stored.id()).hasField("interviewStyle", "unknown");
    }

    @Test
    void insert_watched_storesEmptyWatch() {
        Company stored =
                repository.insert(CompanyFixture.create().unsaved().withWatch().build());

        documents.assertThat(CompanyDocument.COLLECTION, stored.id()).hasField("watch", new Document());
    }

    @Test
    void findById_watchWithPeriodAndReason_readsWatched() {
        mongo.insert(
                new Document("_id", new ObjectId("0123456789abcdef01234567"))
                        .append("name", "Example AG")
                        .append("watch", new Document("until", "2026-12-31").append("reason", "LeetCode")),
                CompanyDocument.COLLECTION);

        assertThat(repository.findById("0123456789abcdef01234567"))
                .get()
                .extracting(Company::watched)
                .isEqualTo(true);
    }

    @Test
    void findById_nameOnly_readsEmptyListsAndUnknownStyle() {
        mongo.insert(
                new Document("_id", new ObjectId("0123456789abcdef01234567")).append("name", "Example AG"),
                CompanyDocument.COLLECTION);

        assertThat(repository.findById("0123456789abcdef01234567"))
                .get()
                .usingRecursiveComparison()
                .ignoringFields("id")
                .isEqualTo(Company.named("Example AG"));
    }
}
