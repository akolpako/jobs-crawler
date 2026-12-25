package io.github.akolpako.jobscrawler.application.port.out.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import org.junit.jupiter.api.Test;

public abstract class ProviderAccessRepositoryContract {

    private static final ModelKey CHECKED = ModelKeyFixture.create()
            .withCheck(Instant.parse("2026-12-05T09:01:00Z"), KeyCheckOutcome.ACCEPTED)
            .withOffered(
                    Instant.parse("2026-12-05T09:01:00Z"),
                    OfferedModelFixture.create(),
                    OfferedModelFixture.of("claude-opus-5-5", "Claude Opus 5.5", "opus")
                            .deprecated()
                            .withWebSearch(null)
                            .withoutLineAndDate())
            .build();

    protected abstract ProviderAccessRepository repository();

    @Test
    void find_nothingSaved_isEmpty() {
        assertThat(repository().find(ProviderKind.ANTHROPIC)).isEmpty();
    }

    @Test
    void save_new_isFoundWithFirstVersion() {
        ModelKey saved = repository().save(CHECKED);

        assertThat(repository().find(ProviderKind.ANTHROPIC)).contains(saved);
        assertThat(saved).isEqualTo(CHECKED.withVersion(0L));
    }

    @Test
    void save_overStored_findsLatest() {
        ModelKey saved = repository().save(CHECKED);
        ModelKey replaced = ModelKeyFixture.create()
                .withKey("sk-test-1111111111111111WxYz")
                .withVersion(saved.version())
                .build();

        repository().save(replaced);

        assertThat(repository().find(ProviderKind.ANTHROPIC)).contains(replaced.withVersion(1L));
    }

    @Test
    void save_newWhileStored_throwsConcurrentUpdate() {
        repository().save(CHECKED);

        assertThatThrownBy(() -> repository().save(CHECKED)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void save_overStoredWithStaleVersion_throwsConcurrentUpdateAndKeepsWinner() {
        ModelKey first = repository().save(CHECKED);
        ModelKey winner = repository().save(first);

        assertThatThrownBy(() -> repository().save(first)).isInstanceOf(ConcurrentUpdateException.class);
        assertThat(repository().find(ProviderKind.ANTHROPIC)).contains(winner);
    }

    @Test
    void delete_stored_leavesNoKey() {
        repository().save(CHECKED);

        repository().delete(ProviderKind.ANTHROPIC);

        assertThat(repository().find(ProviderKind.ANTHROPIC)).isEmpty();
    }

    @Test
    void delete_nothingStored_findsNothing() {
        repository().delete(ProviderKind.ANTHROPIC);

        assertThat(repository().find(ProviderKind.ANTHROPIC)).isEmpty();
    }

    @Test
    void findUnreadable_nothingSaved_isEmpty() {
        assertThat(repository().findUnreadable(ProviderKind.ANTHROPIC)).isEmpty();
    }

    @Test
    void findUnreadable_readableKey_isEmpty() {
        repository().save(CHECKED);

        assertThat(repository().findUnreadable(ProviderKind.ANTHROPIC)).isEmpty();
    }
}
