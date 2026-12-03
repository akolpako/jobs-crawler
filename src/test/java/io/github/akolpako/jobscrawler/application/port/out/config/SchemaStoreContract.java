package io.github.akolpako.jobscrawler.application.port.out.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

public abstract class SchemaStoreContract {

    protected abstract SchemaStore store();

    @Test
    void version_neverRecorded_isZero() {
        assertThat(store().version()).isZero();
    }

    @Test
    void version_recorded_isIt() {
        store().record(3);

        assertThat(store().version()).isEqualTo(3);
    }

    @Test
    void record_lower_keepsHigher() {
        store().record(3);

        store().record(2);

        assertThat(store().version()).isEqualTo(3);
    }

    @Test
    void reset_lower_setsIt() {
        store().record(8);

        store().reset(4);

        assertThat(store().version()).isEqualTo(4);
    }

    @Test
    void reset_neverRecorded_setsIt() {
        store().reset(8);

        assertThat(store().version()).isEqualTo(8);
    }

    @Test
    void tryLock_free_takesLock() {
        assertThat(store().tryLock()).isPresent();
    }

    @Test
    void tryLock_held_isEmpty() {
        store().tryLock();

        assertThat(store().tryLock()).isEmpty();
    }

    @Test
    void tryLock_afterRelease_takesLock() {
        store().tryLock().orElseThrow().release();

        assertThat(store().tryLock()).isPresent();
    }

    @Test
    void release_twice_keepsLockOfNextHolder() {
        SchemaStore.Held first = store().tryLock().orElseThrow();
        first.release();
        store().tryLock().orElseThrow();

        first.release();

        assertThat(store().tryLock()).isEmpty();
    }
}
