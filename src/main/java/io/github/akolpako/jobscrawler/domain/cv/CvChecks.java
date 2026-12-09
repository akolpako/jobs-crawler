package io.github.akolpako.jobscrawler.domain.cv;

import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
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
    private static final Pattern SPACES = Pattern.compile("\\s+");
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

    /**
     * The checks of the CV alone, in the order the interface shows them. Only the checks that apply to the file are
     * given, so none passes for want of something to judge: the rights and the fonts only of a PDF, and of a CV
     * without text (a scan) only what does not read its text. A scan has no fonts to judge, so it gets no fonts check.
     */
    public List<CvFinding> general(Cv cv) {
        CvExtract extract = cv.extract();
        CvFinding.Extraction extraction = extraction(extract);
        boolean pdf = cv.format() == CvFormat.PDF;
        boolean text = extraction.level() != ExtractionLevel.NONE;
        List<CvFinding> findings = new ArrayList<>();
        findings.add(extraction);
        if (pdf) {
            findings.add(new CvFinding.CopyProtection(extract.copyProtected()));
        }
        if (text) {
            findings.add(CvContacts.find(extract));
            findings.add(sections.find(extract.text()));
            findings.add(CvDates.find(extract.text()));
            findings.add(new CvFinding.Length(extract.pages(), extract.words()));
        }
        if (pdf && text) {
            findings.add(new CvFinding.Fonts(notEmbedded(extract)));
        }
        findings.add(new CvFinding.Pictures(extract.pictures()));
        if (text) {
            findings.add(new CvFinding.Layout(extract.columns(), extract.tables(), extract.textBoxes()));
            findings.add(new CvFinding.Characters(oddCharacters(extract.text())));
        }
        findings.add(new CvFinding.FileSize(cv.size()));
        if (text) {
            findings.add(new CvFinding.Language(extract.language()));
        }
        return List.copyOf(findings);
    }

    private static List<String> notEmbedded(CvExtract extract) {
        return extract.fonts().stream()
                .filter(font -> !font.embedded())
                .map(CvFont::name)
                .distinct()
                .toList();
    }

    /** Whether a parser reads any text of the CV, the condition of a model reading it. */
    public static boolean hasText(CvExtract extract) {
        return extraction(extract).level() != ExtractionLevel.NONE;
    }

    /**
     * The checks of the CV against a vacancy: its technical words, its language and its role. A role that is nothing
     * but gender marks and the workload gives no headline check. A CV without text gives none: there is nothing to
     * compare.
     */
    public List<CvFinding> forVacancy(CvExtract extract, CvVacancy vacancy) {
        String text = vacancy.text();
        String cvText = CvTerms.normalize(extract.text());
        List<CvKeyword> keywords = text == null
                ? List.of()
                : ShapeKeywords.of(text).stream()
                        .map(term -> new CvKeyword(term, null, CvTerms.contains(cvText, term)))
                        .toList();
        return forVacancy(extract, vacancy, new CvFinding.Keywords(KeywordSource.SHAPE, keywords));
    }

    /**
     * The checks of the CV against a vacancy with the words the model picked for it in place of the words told by
     * their shape. A word counts as found when the CV has it or any of its other spellings.
     */
    public List<CvFinding> forVacancy(CvExtract extract, CvVacancy vacancy, List<FitKeyword> picked) {
        String cvText = CvTerms.normalize(extract.text());
        List<CvKeyword> keywords = picked.stream()
                .map(word -> new CvKeyword(word.term(), word.importance(), hasAny(cvText, word)))
                .toList();
        return forVacancy(extract, vacancy, new CvFinding.Keywords(KeywordSource.MODEL, keywords));
    }

    private static boolean hasAny(String cvText, FitKeyword word) {
        return CvTerms.contains(cvText, word.term())
                || word.alsoAs().stream().anyMatch(other -> CvTerms.contains(cvText, other));
    }

    private List<CvFinding> forVacancy(CvExtract extract, CvVacancy vacancy, CvFinding.Keywords keywords) {
        if (!hasText(extract)) {
            return List.of();
        }
        String text = vacancy.text();
        String language = vacancy.language();
        if (language == null && text != null) {
            language = CvLanguage.of(text);
        }
        String role = checkedRole(vacancy.role());
        CvFinding.LanguageMatch languageMatch = new CvFinding.LanguageMatch(language, extract.language());
        if (role.isEmpty()) {
            return List.of(keywords, languageMatch);
        }
        return List.of(keywords, languageMatch, new CvFinding.Headline(namesRole(extract.text(), role), role));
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

    /** The role without the gender marks and the workload, as the headline is checked against it. */
    static String checkedRole(String role) {
        String bare = PERCENT.matcher(GENDER.matcher(role).replaceAll(" ")).replaceAll(" ");
        return SPACES.matcher(bare).replaceAll(" ").strip();
    }

    static boolean namesRole(String cvText, String role) {
        String top = CvTerms.normalize(cvText.substring(0, Math.min(cvText.length(), HEADLINE_CHARS)));
        List<String> words = ROLE_WORD
                .matcher(checkedRole(role))
                .results()
                .map(match -> match.group().toLowerCase(Locale.ROOT))
                .filter(word -> word.length() > 1 && !NOT_ROLE.contains(word))
                .toList();
        return words.stream().allMatch(word -> CvTerms.contains(top, word));
    }
}
