package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.cv.ContactPlace;
import io.github.akolpako.jobscrawler.domain.cv.CvDateFormat;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.CvFindingKey;
import io.github.akolpako.jobscrawler.domain.cv.CvSection;
import io.github.akolpako.jobscrawler.domain.cv.CvSeverity;
import io.github.akolpako.jobscrawler.domain.cv.ExtractionLevel;
import io.github.akolpako.jobscrawler.domain.cv.KeywordSource;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What one check of the CV found; the interface words it from {@code key}, {@code severity} and the values. {@code key}
 * says which values are set: {@code extraction} has {@code level}, {@code chars}, {@code pagesWithoutText},
 * {@code unmapped}; {@code contacts} has {@code email}, {@code phone}, {@code linkedin}; {@code sections} has
 * {@code found}, {@code missing}; {@code dates} has {@code formats}, {@code ranges}, {@code descending}; {@code length}
 * has {@code pages} ({@code null} for a .docx) and {@code words}; {@code fonts} has {@code fonts}, the fonts not
 * embedded; {@code pictures} has {@code count}; {@code layout} has {@code columns}, {@code tables},
 * {@code textBoxes}; {@code characters} has {@code examples}; {@code file_size} has {@code size}; {@code language}
 * has {@code language}; {@code keywords} has {@code source} and {@code keywords}; {@code language_match} has
 * {@code vacancyLanguage} and {@code language}, the CV's. {@code headline} has {@code role}, the role of the vacancy as it was
 * checked. {@code copy_protection} says all by its severity. Values a key does not have are {@code null}, lists empty.
 */
record CvFindingBody(
        @KeysOf(CvFindingKey.class) String key,
        @KeysOf(CvSeverity.class) String severity,
        @KeysOf(ExtractionLevel.class) @Nullable String level,
        @Nullable Integer chars,
        List<Integer> pagesWithoutText,
        @Nullable Integer unmapped,
        @KeysOf(ContactPlace.class) @Nullable String email,
        @KeysOf(ContactPlace.class) @Nullable String phone,
        @KeysOf(ContactPlace.class) @Nullable String linkedin,
        @KeysOf(CvSection.class) List<String> found,
        @KeysOf(CvSection.class) List<String> missing,
        @KeysOf(CvDateFormat.class) List<String> formats,
        @Nullable Integer ranges,
        @Nullable Boolean descending,
        @Nullable Integer pages,
        @Nullable Integer words,
        List<String> fonts,
        @Nullable Integer count,
        @Nullable Integer columns,
        @Nullable Integer tables,
        @Nullable Integer textBoxes,
        List<String> examples,
        @Nullable Integer size,
        @Nullable String language,
        @Nullable String vacancyLanguage,
        @KeysOf(KeywordSource.class) @Nullable String source,
        List<CvKeywordBody> keywords,
        @Nullable String role) {

    static CvFindingBody from(CvFinding finding) {
        Values values = new Values(finding);
        switch (finding) {
            case CvFinding.Extraction extraction -> values.extraction(extraction);
            case CvFinding.CopyProtection ignored -> {}
            case CvFinding.Contacts contacts -> values.contacts(contacts);
            case CvFinding.Sections sections -> values.sections(sections);
            case CvFinding.Dates dates -> values.dates(dates);
            case CvFinding.Length length -> values.length(length);
            case CvFinding.Fonts fonts -> values.fonts = fonts.notEmbedded();
            case CvFinding.Pictures pictures -> values.count = pictures.count();
            case CvFinding.Layout layout -> values.layout(layout);
            case CvFinding.Characters characters -> values.examples = characters.examples();
            case CvFinding.FileSize size -> values.size = size.bytes();
            case CvFinding.Language language -> values.language = language.language();
            case CvFinding.Keywords keywords -> values.keywords(keywords);
            case CvFinding.LanguageMatch match -> values.languageMatch(match);
            case CvFinding.Headline headline -> values.role = headline.role();
        }
        return values.body();
    }

    private static List<String> keys(List<? extends Enum<?>> constants) {
        return constants.stream().map(ApiKeys::of).toList();
    }

    /** The values of one finding while they are gathered. */
    private static final class Values {

        private final String key;
        private final String severity;
        private @Nullable String level;
        private @Nullable Integer chars;
        private List<Integer> pagesWithoutText = List.of();
        private @Nullable Integer unmapped;
        private @Nullable String email;
        private @Nullable String phone;
        private @Nullable String linkedin;
        private List<String> found = List.of();
        private List<String> missing = List.of();
        private List<String> formats = List.of();
        private @Nullable Integer ranges;
        private @Nullable Boolean descending;
        private @Nullable Integer pages;
        private @Nullable Integer words;
        private List<String> fonts = List.of();
        private @Nullable Integer count;
        private @Nullable Integer columns;
        private @Nullable Integer tables;
        private @Nullable Integer textBoxes;
        private List<String> examples = List.of();
        private @Nullable Integer size;
        private @Nullable String language;
        private @Nullable String vacancyLanguage;
        private @Nullable String source;
        private List<CvKeywordBody> keywords = List.of();
        private @Nullable String role;

        private Values(CvFinding finding) {
            this.key = ApiKeys.of(finding.key());
            this.severity = ApiKeys.of(finding.severity());
        }

        private void extraction(CvFinding.Extraction extraction) {
            level = ApiKeys.of(extraction.level());
            chars = extraction.chars();
            pagesWithoutText = extraction.pagesWithoutText();
            unmapped = extraction.unmapped();
        }

        private void contacts(CvFinding.Contacts contacts) {
            email = ApiKeys.of(contacts.email());
            phone = ApiKeys.of(contacts.phone());
            linkedin = ApiKeys.of(contacts.linkedin());
        }

        private void sections(CvFinding.Sections sections) {
            found = keys(sections.found());
            missing = keys(sections.missing());
        }

        private void dates(CvFinding.Dates dates) {
            formats = keys(dates.formats());
            ranges = dates.ranges();
            descending = dates.descending();
        }

        private void length(CvFinding.Length length) {
            pages = length.pages();
            words = length.words();
        }

        private void layout(CvFinding.Layout layout) {
            columns = layout.columns();
            tables = layout.tables();
            textBoxes = layout.textBoxes();
        }

        private void keywords(CvFinding.Keywords found) {
            source = ApiKeys.of(found.source());
            keywords = found.keywords().stream().map(CvKeywordBody::from).toList();
        }

        private void languageMatch(CvFinding.LanguageMatch match) {
            vacancyLanguage = match.vacancyLanguage();
            language = match.cvLanguage();
        }

        private CvFindingBody body() {
            return new CvFindingBody(
                    key,
                    severity,
                    level,
                    chars,
                    pagesWithoutText,
                    unmapped,
                    email,
                    phone,
                    linkedin,
                    found,
                    missing,
                    formats,
                    ranges,
                    descending,
                    pages,
                    words,
                    fonts,
                    count,
                    columns,
                    tables,
                    textBoxes,
                    examples,
                    size,
                    language,
                    vacancyLanguage,
                    source,
                    keywords,
                    role);
        }
    }
}
