package io.github.akolpako.jobscrawler.application.port.out.collect;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

public abstract class CollectLockContract {

    protected abstract CollectLock lock();

    /** Makes the held lock run out, as when its holder died and stopped keeping it alive. */
    protected abstract void expireHeldLock();

    @Test
    void tryAcquire_free_takesLock() {
        assertThat(lock().tryAcquire()).isPresent();
    }

    @Test
    void tryAcquire_held_isEmpty() {
        lock().tryAcquire();

        assertThat(lock().tryAcquire()).isEmpty();
    }

    @Test
    void tryAcquire_afterRelease_takesLock() {
        lock().tryAcquire().orElseThrow().release();

        assertThat(lock().tryAcquire()).isPresent();
    }

    @Test
    void tryAcquire_afterExpiry_takesLock() {
        lock().tryAcquire();
        expireHeldLock();

        assertThat(lock().tryAcquire()).isPresent();
    }

    @Test
    void held_free_isFalse() {
        assertThat(lock().held()).isFalse();
    }

    @Test
    void held_taken_isTrue() {
        lock().tryAcquire();

        assertThat(lock().held()).isTrue();
    }

    @Test
    void held_afterRelease_isFalse() {
        lock().tryAcquire().orElseThrow().release();

        assertThat(lock().held()).isFalse();
    }

    @Test
    void held_afterExpiry_isFalse() {
        lock().tryAcquire();
        expireHeldLock();

        assertThat(lock().held()).isFalse();
    }

    @Test
    void release_twice_keepsLockOfNextHolder() {
        CollectLock.Held first = lock().tryAcquire().orElseThrow();
        first.release();
        lock().tryAcquire().orElseThrow();

        first.release();

        assertThat(lock().tryAcquire()).isEmpty();
    }
}
