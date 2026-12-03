package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.time.Instant;
import java.util.List;

/**
 * A check of a CV file: by Resume-Matcher, which read {@link #CV_FILE} in full, skipped the photo and found two words
 * of the vacancy missing, or by the words only. {@link #result()} is what the agent reports, {@link #build()} what
 * the server keeps.
 */
public final class CvCheckFixture {

    public static final String CV_FILE = "/Users/me/Documents/applications/Example AG/CV_Andrea_Muster.pdf";
    public static final FileRef CV = new FileRef(FileRef.Kind.CV, CV_FILE);
    public static final Instant CHECKED_AT = Instant.parse("2026-11-14T10:00:00Z");

    private final boolean parsed;
    private String file = CV_FILE;
    private Instant checkedAt = CHECKED_AT;
    private CvCheck.Extractability extractability = CvCheck.Extractability.FULL;
    private List<String> parseIssues = List.of("The photo is skipped.");
    private List<String> gaps = List.of("Kafka Streams", "Terraform");

    private CvCheckFixture(boolean parsed) {
        this.parsed = parsed;
    }

    public static CvCheckFixture parsed() {
        return new CvCheckFixture(true);
    }

    /** The skill's own check without Resume-Matcher: no extractability, no notes of a parser. */
    public static CvCheckFixture wordsOnly() {
        return new CvCheckFixture(false).withGaps(List.of("Kotlin", "Azure"));
    }

    public CvCheckFixture withFile(String file) {
        this.file = file;
        return this;
    }

    public CvCheckFixture withCheckedAt(Instant checkedAt) {
        this.checkedAt = checkedAt;
        return this;
    }

    public CvCheckFixture withExtractability(CvCheck.Extractability extractability) {
        this.extractability = extractability;
        return this;
    }

    public CvCheckFixture withParseIssues(List<String> parseIssues) {
        this.parseIssues = parseIssues;
        return this;
    }

    public CvCheckFixture withGaps(List<String> gaps) {
        this.gaps = gaps;
        return this;
    }

    public CvCheck.Result result() {
        return parsed ? new CvCheck.Parsed(file, extractability, parseIssues, gaps) : new CvCheck.WordsOnly(file, gaps);
    }

    public CvCheck build() {
        return new CvCheck(checkedAt, result());
    }
}
