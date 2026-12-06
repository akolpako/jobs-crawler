package io.github.akolpako.jobscrawler.domain.cv;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The checks of a CV that need no model: what a parser of an applicant tracking system reads of it, and how it meets
 * a vacancy. They are a function of what the server read at upload, never stored, so a changed rule applies to the
 * stored CV at once.
 */
public final class CvChecks {

    /** Fewer visible characters with pictures in the file make a picture of a CV. */
    public static final int SCAN_CHARS = 200;

    /** A share of letters that map to no character past which the text counts as partly read, in percent. */
    public static final int UNMAPPED_PERCENT = 1;

    /** The top of the CV, where its headline stands. */
    public static final int HEADLINE_CHARS = 300;

    private static final Set<Integer> LIGATURES = Set.of(0xFB00, 0xFB01, 0xFB02, 0xFB03, 0xFB04, 0xFB05, 0xFB06);
    private static final Set<Integer> RARE_MARKERS = Set.of(
            (int) '➢', (int) '➤', (int) '►', (int) '❖', (int) '◆', (int) '♦', (int) '■', (int) '□', (int) '✓',
            (int) '✔', (int) '☐', (int) '⮚', (int) '➔');

    private static final Pattern GENDER =
            Pattern.compile("\\(?\\b[mwfdhx]\\s*/\\s*[mwfdhx](\\s*/\\s*[mwfdhx*])?\\)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern PERCENT = Pattern.compile("\\d+\\s*(?:[-–]\\s*\\d+\\s*)?%");
    private static final Pattern ROLE_WORD = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}.+#]*");
    private static final Set<String> NOT_ROLE = Set.of(
            "senior",
            "sr",
            "junior",
            "jr",
            "mid",
            "lead",
            "principal",
            "staff",
            "head",
            "and",
            "und",
            "et",
            "of",
            "for",
            "in",
            "with",
            "the",
            "der",
            "die",
            "das",
            "de",
            "des",
            "du",
            "la",
            "le",
            "für",
            "mit",
            "pour");

    private final SectionDictionary sections;

    public CvChecks(SectionDictionary sections) {
        this.sections = Objects.requireNonNull(sections, "sections");
    }

    /** The checks of the CV alone, in the order the interface shows them. */
    public List<CvFinding> general(Cv cv) {
        CvExtract extract = cv.extract();
        return List.of(
                extraction(extract),
                new CvFinding.CopyProtection(extract.copyProtected()),
                CvContacts.find(extract),
                sections.find(extract.text()),
                CvDates.find(extract.text()),
                new CvFinding.Length(extract.pages(), extract.words()),
                new CvFinding.Fonts(extract.fonts().stream()
                        .filter(font -> !font.embedded())
                        .map(CvFont::name)
                        .distinct()
                        .toList()),
                new CvFinding.Pictures(extract.pictures()),
                new CvFinding.Layout(extract.columns(), extract.tables(), extract.textBoxes()),
                new CvFinding.Characters(oddCharacters(extract.text())),
                new CvFinding.FileSize(cv.size()),
                new CvFinding.Language(extract.language()));
    }

    /** Whether a parser reads any text of the CV, the condition of a model reading it. */
    public static boolean hasText(CvExtract extract) {
        return extraction(extract).level() != ExtractionLevel.NONE;
    }

    /** The checks of the CV against a vacancy: its technical words, its language and its role. */
    public List<CvFinding> forVacancy(CvExtract extract, CvVacancy vacancy) {
        String text = vacancy.text();
        String cvText = CvTerms.normalize(extract.text());
        List<CvKeyword> keywords = text == null
                ? List.of()
                : ShapeKeywords.of(text).stream()
                        .map(term -> new CvKeyword(term, null, CvTerms.contains(cvText, term)))
                        .toList();
        String language = vacancy.language();
        if (language == null && text != null) {
            language = CvLanguage.of(text);
        }
        return List.of(
                new CvFinding.Keywords(KeywordSource.SHAPE, keywords),
                new CvFinding.LanguageMatch(language, extract.language()),
                new CvFinding.Headline(namesRole(extract.text(), vacancy.role())));
    }

    static CvFinding.Extraction extraction(CvExtract extract) {
        int chars = (int) extract.text()
                .codePoints()
                .filter(c -> !Character.isWhitespace(c))
                .count();
        ExtractionLevel level = level(extract, chars);
        return new CvFinding.Extraction(level, chars, extract.pagesWithoutText(), extract.unmapped());
    }

    private static ExtractionLevel level(CvExtract extract, int chars) {
        if (chars == 0 || (chars < SCAN_CHARS && extract.pictures() > 0)) {
            return ExtractionLevel.NONE;
        }
        boolean lost = (long) extract.unmapped() * 100 > (long) chars * UNMAPPED_PERCENT;
        return lost || !extract.pagesWithoutText().isEmpty() ? ExtractionLevel.PARTIAL : ExtractionLevel.FULL;
    }

    static List<String> oddCharacters(String text) {
        Set<String> examples = new LinkedHashSet<>();
        for (String word : text.split("\\s+")) {
            if (examples.size() == CvFinding.Characters.EXAMPLES) {
                break;
            }
            if (word.codePoints().anyMatch(c -> LIGATURES.contains(c) || RARE_MARKERS.contains(c))) {
                examples.add(word);
            }
        }
        return new ArrayList<>(examples);
    }

    static boolean namesRole(String cvText, String role) {
        String top = CvTerms.normalize(cvText.substring(0, Math.min(cvText.length(), HEADLINE_CHARS)));
        String bare = PERCENT.matcher(GENDER.matcher(role).replaceAll(" ")).replaceAll(" ");
        List<String> words = ROLE_WORD
                .matcher(bare)
                .results()
                .map(match -> match.group().toLowerCase(Locale.ROOT))
                .filter(word -> word.length() > 1 && !NOT_ROLE.contains(word))
                .toList();
        return words.stream().allMatch(word -> CvTerms.contains(top, word));
    }
}
