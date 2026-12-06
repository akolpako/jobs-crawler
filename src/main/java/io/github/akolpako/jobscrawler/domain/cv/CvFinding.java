package io.github.akolpako.jobscrawler.domain.cv;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What one check found. The server writes no text: a finding carries its key, its severity and its values, and the
 * interface words them in the user's language.
 */
public sealed interface CvFinding {

    CvFindingKey key();

    CvSeverity severity();

    /**
     * @param chars visible characters of the text
     */
    record Extraction(ExtractionLevel level, int chars, List<Integer> pagesWithoutText, int unmapped)
            implements CvFinding {

        public Extraction {
            Objects.requireNonNull(level, "level");
            pagesWithoutText = List.copyOf(pagesWithoutText);
        }

        @Override
        public CvFindingKey key() {
            return CvFindingKey.EXTRACTION;
        }

        @Override
        public CvSeverity severity() {
            return switch (level) {
                case FULL -> CvSeverity.OK;
                case PARTIAL -> CvSeverity.WARN;
                case NONE -> CvSeverity.FAIL;
            };
        }
    }

    /** Some parsers honour a PDF's ban on extracting its text and read nothing. */
    record CopyProtection(boolean forbidden) implements CvFinding {

        @Override
        public CvFindingKey key() {
            return CvFindingKey.COPY_PROTECTION;
        }

        @Override
        public CvSeverity severity() {
            return forbidden ? CvSeverity.WARN : CvSeverity.OK;
        }
    }

    /** Where the contacts are; the addresses themselves are not given. */
    record Contacts(ContactPlace email, ContactPlace phone, ContactPlace linkedin) implements CvFinding {

        public Contacts {
            Objects.requireNonNull(email, "email");
            Objects.requireNonNull(phone, "phone");
            Objects.requireNonNull(linkedin, "linkedin");
        }

        @Override
        public CvFindingKey key() {
            return CvFindingKey.CONTACTS;
        }

        @Override
        public CvSeverity severity() {
            if (email == ContactPlace.MISSING && phone == ContactPlace.MISSING) {
                return CvSeverity.FAIL;
            }
            boolean hidden = List.of(email, phone, linkedin).contains(ContactPlace.HEADER_ONLY);
            return hidden ? CvSeverity.WARN : CvSeverity.OK;
        }
    }

    record Sections(List<CvSection> found, List<CvSection> missing) implements CvFinding {

        public Sections {
            found = List.copyOf(found);
            missing = List.copyOf(missing);
        }

        @Override
        public CvFindingKey key() {
            return CvFindingKey.SECTIONS;
        }

        @Override
        public CvSeverity severity() {
            boolean required = missing.stream().anyMatch(CvSection.REQUIRED::contains);
            return required ? CvSeverity.WARN : CvSeverity.OK;
        }
    }

    /**
     * @param formats    the formats of the periods' ends, in the order they first appear
     * @param ranges     the periods found
     * @param descending whether every period starts no later than the one above it
     */
    record Dates(List<CvDateFormat> formats, int ranges, boolean descending) implements CvFinding {

        public Dates {
            formats = List.copyOf(formats);
        }

        @Override
        public CvFindingKey key() {
            return CvFindingKey.DATES;
        }

        @Override
        public CvSeverity severity() {
            if (!descending) {
                return CvSeverity.WARN;
            }
            return formats.size() > 1 ? CvSeverity.INFO : CvSeverity.OK;
        }
    }

    /** @param pages {@code null} for a .docx, which has no pages */
    record Length(@Nullable Integer pages, int words) implements CvFinding {

        public static final int OK_PAGES = 2;
        public static final int INFO_PAGES = 3;
        public static final int OK_WORDS = 1_000;
        public static final int INFO_WORDS = 1_500;

        @Override
        public CvFindingKey key() {
            return CvFindingKey.LENGTH;
        }

        @Override
        public CvSeverity severity() {
            CvSeverity byWords =
                    words <= OK_WORDS ? CvSeverity.OK : words <= INFO_WORDS ? CvSeverity.INFO : CvSeverity.WARN;
            Integer counted = pages;
            if (counted == null || counted <= OK_PAGES) {
                return byWords;
            }
            return byWords.or(counted <= INFO_PAGES ? CvSeverity.INFO : CvSeverity.WARN);
        }
    }

    /** @param notEmbedded fonts the file does not carry: on another machine its text lies otherwise */
    record Fonts(List<String> notEmbedded) implements CvFinding {

        public Fonts {
            notEmbedded = List.copyOf(notEmbedded);
        }

        @Override
        public CvFindingKey key() {
            return CvFindingKey.FONTS;
        }

        @Override
        public CvSeverity severity() {
            return notEmbedded.isEmpty() ? CvSeverity.OK : CvSeverity.WARN;
        }
    }

    /** Parsers skip pictures, and a text in a picture is lost. */
    record Pictures(int count) implements CvFinding {

        @Override
        public CvFindingKey key() {
            return CvFindingKey.PICTURES;
        }

        @Override
        public CvSeverity severity() {
            return count > 0 ? CvSeverity.INFO : CvSeverity.OK;
        }
    }

    /** Some parsers mix the lines of columns or skip text boxes. */
    record Layout(int columns, int tables, int textBoxes) implements CvFinding {

        @Override
        public CvFindingKey key() {
            return CvFindingKey.LAYOUT;
        }

        @Override
        public CvSeverity severity() {
            return columns > 1 || tables > 0 || textBoxes > 0 ? CvSeverity.WARN : CvSeverity.OK;
        }
    }

    /**
     * Ligatures break a word for a search, rare list markers come out as garbage.
     *
     * @param examples up to {@link #EXAMPLES} words that hold one
     */
    record Characters(List<String> examples) implements CvFinding {

        public static final int EXAMPLES = 5;

        public Characters {
            examples = List.copyOf(examples);
        }

        @Override
        public CvFindingKey key() {
            return CvFindingKey.CHARACTERS;
        }

        @Override
        public CvSeverity severity() {
            return examples.isEmpty() ? CvSeverity.OK : CvSeverity.WARN;
        }
    }

    /** Portals often limit the size of the file. */
    record FileSize(int bytes) implements CvFinding {

        public static final int INFO_BYTES = 2 * 1024 * 1024;

        @Override
        public CvFindingKey key() {
            return CvFindingKey.FILE_SIZE;
        }

        @Override
        public CvSeverity severity() {
            return bytes > INFO_BYTES ? CvSeverity.INFO : CvSeverity.OK;
        }
    }

    /** @param language {@code null} when the server cannot tell it */
    record Language(@Nullable String language) implements CvFinding {

        @Override
        public CvFindingKey key() {
            return CvFindingKey.LANGUAGE;
        }

        @Override
        public CvSeverity severity() {
            return CvSeverity.INFO;
        }
    }

    /** The words of the vacancy, found or not; there is no score. */
    record Keywords(KeywordSource source, List<CvKeyword> keywords) implements CvFinding {

        public Keywords {
            Objects.requireNonNull(source, "source");
            keywords = List.copyOf(keywords);
        }

        @Override
        public CvFindingKey key() {
            return CvFindingKey.KEYWORDS;
        }

        @Override
        public CvSeverity severity() {
            return keywords.stream().allMatch(CvKeyword::found) ? CvSeverity.OK : CvSeverity.INFO;
        }
    }

    /** @param vacancyLanguage {@code null} when neither the translation nor the text tell it */
    record LanguageMatch(
            @Nullable String vacancyLanguage, @Nullable String cvLanguage) implements CvFinding {

        @Override
        public CvFindingKey key() {
            return CvFindingKey.LANGUAGE_MATCH;
        }

        @Override
        public CvSeverity severity() {
            String vacancy = vacancyLanguage;
            String cv = cvLanguage;
            return vacancy == null || cv == null || vacancy.equals(cv) ? CvSeverity.OK : CvSeverity.INFO;
        }
    }

    /**
     * @param named whether the top of the CV names the role of the vacancy
     * @param role  the role as it was checked: without the gender marks and the workload
     */
    record Headline(boolean named, String role) implements CvFinding {

        public Headline {
            Objects.requireNonNull(role, "role");
        }

        @Override
        public CvFindingKey key() {
            return CvFindingKey.HEADLINE;
        }

        @Override
        public CvSeverity severity() {
            return named ? CvSeverity.OK : CvSeverity.INFO;
        }
    }
}
