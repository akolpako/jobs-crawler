package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class PlaceAliasTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:00:00Z");
    private static final Instant LATER = NOW.plusSeconds(1800);
    private static final SpellingLease BATCH_ONE = new SpellingLease("b1", LATER);

    @Nested
    class Free {

        @Test
        void free_pendingWithoutLease_isFree() {
            assertThat(PlaceAliasFixture.create().build().free(NOW)).isTrue();
        }

        @Test
        void free_leaseRunning_isNotFree() {
            assertThat(PlaceAliasFixture.create().leased("b1", LATER).build().free(NOW))
                    .isFalse();
        }

        @Test
        void free_leaseRanOut_isFree() {
            assertThat(PlaceAliasFixture.create().leased("b1", NOW).build().free(NOW))
                    .isTrue();
        }

        @Test
        void free_marked_isNotFree() {
            assertThat(PlaceAliasFixture.create().unsure().build().free(NOW)).isFalse();
        }
    }

    @Nested
    class LeftToUser {

        @Test
        void leftToUser_agentCouldNotMarkIt_isTrue() {
            assertThat(PlaceAliasFixture.create().unsure().build().leftToUser()).isTrue();
            assertThat(PlaceAliasFixture.create().ambiguous().build().leftToUser())
                    .isTrue();
        }

        @Test
        void leftToUser_markTakenOff_isTrueAlsoWhileABatchHoldsIt() {
            PlaceAlias takenOff = PlaceAliasFixture.create().waitingByUser().build();

            assertThat(takenOff.leftToUser()).isTrue();
            assertThat(takenOff.lease(BATCH_ONE, NOW).leftToUser()).isTrue();
        }

        @Test
        void leftToUser_newOrMarked_isFalse() {
            assertThat(PlaceAliasFixture.create().build().leftToUser()).isFalse();
            assertThat(PlaceAliasFixture.create().remote().build().leftToUser()).isFalse();
            assertThat(PlaceAliasFixture.create().noPlace().build().leftToUser())
                    .isFalse();
            assertThat(PlaceAliasFixture.create().resolved("zug").build().leftToUser())
                    .isFalse();
        }
    }

    @Nested
    class Lease {

        @Test
        void lease_free_isHeldByTheBatch() {
            PlaceAlias leased = PlaceAliasFixture.create().build().lease(BATCH_ONE, NOW);

            assertThat(leased.state()).isEqualTo(new AliasState.Pending(BATCH_ONE));
        }

        @Test
        void lease_heldByAnotherBatch_throws() {
            PlaceAlias held = PlaceAliasFixture.create().leased("b2", LATER).build();

            assertThatThrownBy(() -> held.lease(BATCH_ONE, NOW)).isInstanceOf(IllegalStateException.class);
        }

        @Test
        void leasedTo_ownBatch_isTrue() {
            assertThat(PlaceAliasFixture.create().leased("b1", LATER).build().leasedTo("b1", NOW))
                    .isTrue();
        }

        @Test
        void leasedTo_otherBatch_isFalse() {
            assertThat(PlaceAliasFixture.create().leased("b2", LATER).build().leasedTo("b1", NOW))
                    .isFalse();
        }

        @Test
        void leasedTo_leaseRanOut_isFalse() {
            assertThat(PlaceAliasFixture.create().leased("b1", NOW).build().leasedTo("b1", NOW))
                    .isFalse();
        }

        @Test
        void marked_leased_dropsTheLease() {
            PlaceAlias leased = PlaceAliasFixture.create().leased("b1", LATER).build();

            PlaceAlias marked = leased.marked(new AliasState.Remote(), Actor.AGENT, NOW);

            assertThat(marked.free(NOW)).isFalse();
            assertThat(marked.leasedTo("b1", NOW)).isFalse();
        }
    }
}
