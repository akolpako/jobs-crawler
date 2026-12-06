package io.github.akolpako.jobscrawler.application.port.out.cv;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

public abstract class CvFileStoreContract {

    private static final Instant AT = Instant.parse("2026-12-01T09:00:00Z");
    private static final Instant MINUTE_LATER = AT.plus(Duration.ofMinutes(1));
    private static final byte[] BYTES = "%PDF-1.7 made-up".getBytes(StandardCharsets.US_ASCII);

    protected abstract CvFileStore files();

    @Test
    void find_inserted_returnsBytes() {
        files().insert("cv-1", BYTES, AT);

        assertThat(files().find("cv-1")).hasValue(BYTES);
    }

    @Test
    void find_unknown_isEmpty() {
        assertThat(files().find("cv-1")).isEmpty();
    }

    @Test
    void delete_one_keepsOthers() {
        files().insert("cv-1", BYTES, AT);
        files().insert("cv-2", BYTES, AT);

        files().delete("cv-1");

        assertThat(files().find("cv-1")).isEmpty();
        assertThat(files().find("cv-2")).isPresent();
    }

    @Test
    void deleteOrphans_olderOnes_deletesAllButKept() {
        files().insert("kept", BYTES, AT);
        files().insert("orphan", BYTES, AT);
        files().insert("fresh", BYTES, MINUTE_LATER);

        long deleted = files().deleteOrphans("kept", MINUTE_LATER);

        assertThat(deleted).isOne();
        assertThat(files().find("kept")).isPresent();
        assertThat(files().find("orphan")).isEmpty();
        assertThat(files().find("fresh")).isPresent();
    }

    @Test
    void deleteOrphans_noneKept_deletesEveryOlderOne() {
        files().insert("orphan", BYTES, AT);

        long deleted = files().deleteOrphans(null, MINUTE_LATER);

        assertThat(deleted).isOne();
        assertThat(files().find("orphan")).isEmpty();
    }
}
