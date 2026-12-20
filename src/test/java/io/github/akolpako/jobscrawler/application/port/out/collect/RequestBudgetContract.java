package io.github.akolpako.jobscrawler.application.port.out.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

public abstract class RequestBudgetContract {

    protected static final LocalDate DAY = LocalDate.of(2026, 11, 14);

    protected abstract RequestBudget budget();

    @Test
    void reserve_enoughLeft_grantsAll() {
        assertThat(budget().reserve("jobsch", DAY, 10, 400)).isEqualTo(10);
    }

    @Test
    void reserve_lessLeftThanWanted_grantsRest() {
        budget().reserve("jobsch", DAY, 395, 400);

        assertThat(budget().reserve("jobsch", DAY, 10, 400)).isEqualTo(5);
    }

    @Test
    void reserve_budgetSpent_grantsNothing() {
        budget().reserve("jobsch", DAY, 400, 400);

        assertThat(budget().reserve("jobsch", DAY, 10, 400)).isZero();
    }

    @Test
    void reserve_limitBelowReserved_grantsNothing() {
        budget().reserve("jobsch", DAY, 100, 400);

        assertThat(budget().reserve("jobsch", DAY, 10, 50)).isZero();
    }

    @Test
    void reserve_afterLimitBelowReserved_keepsReserved() {
        budget().reserve("jobsch", DAY, 100, 400);
        budget().reserve("jobsch", DAY, 10, 50);

        assertThat(budget().reserve("jobsch", DAY, 10, 105)).isEqualTo(5);
    }

    @Test
    void reserve_otherDay_hasOwnBudget() {
        budget().reserve("jobsch", DAY, 400, 400);

        assertThat(budget().reserve("jobsch", DAY.plusDays(1), 10, 400)).isEqualTo(10);
    }

    @Test
    void reserve_otherSource_hasOwnBudget() {
        budget().reserve("jobsch", DAY, 400, 400);

        assertThat(budget().reserve("linkedin", DAY, 10, 400)).isEqualTo(10);
    }

    @Test
    void giveBack_partOfReserved_lowersIt() {
        budget().reserve("jobsch", DAY, 10, 400);

        budget().giveBack("jobsch", DAY, 4);

        assertThat(budget().reserved("jobsch", DAY)).isEqualTo(6);
    }

    @Test
    void reserve_afterGiveBack_grantsItAgain() {
        budget().reserve("jobsch", DAY, 400, 400);
        budget().giveBack("jobsch", DAY, 4);

        assertThat(budget().reserve("jobsch", DAY, 10, 400)).isEqualTo(4);
    }

    @Test
    void giveBack_moreThanReserved_leavesZero() {
        budget().reserve("jobsch", DAY, 3, 400);

        budget().giveBack("jobsch", DAY, 10);

        assertThat(budget().reserved("jobsch", DAY)).isZero();
    }

    @Test
    void giveBack_nothingReserved_isZero() {
        budget().giveBack("jobsch", DAY, 10);

        assertThat(budget().reserved("jobsch", DAY)).isZero();
    }

    @Test
    void giveBack_reservedDay_leavesOtherDaysAndSources() {
        budget().reserve("jobsch", DAY, 10, 400);
        budget().reserve("jobsch", DAY.plusDays(1), 20, 400);
        budget().reserve("linkedin", DAY, 30, 400);

        budget().giveBack("jobsch", DAY, 5);

        assertThat(List.of(
                        budget().reserved("jobsch", DAY),
                        budget().reserved("jobsch", DAY.plusDays(1)),
                        budget().reserved("linkedin", DAY)))
                .containsExactly(5, 20, 30);
    }

    @Test
    void giveBack_nothingUnused_isRefused() {
        assertThatThrownBy(() -> budget().giveBack("jobsch", DAY, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reserved_nothingReserved_isZero() {
        assertThat(budget().reserved("jobsch", DAY)).isZero();
    }

    @Test
    void reserved_afterReservations_countsThemForTheDayAndSource() {
        budget().reserve("jobsch", DAY, 10, 400);
        budget().reserve("jobsch", DAY, 10, 400);
        budget().reserve("jobsch", DAY.plusDays(1), 10, 400);
        budget().reserve("linkedin", DAY, 10, 400);

        assertThat(budget().reserved("jobsch", DAY)).isEqualTo(20);
    }

    @Test
    void reserve_afterClear_grantsTheWholeLimitAgain() {
        budget().reserve("jobsch", DAY, 400, 400);
        budget().clear("jobsch", DAY);

        assertThat(budget().reserve("jobsch", DAY, 400, 400)).isEqualTo(400);
    }

    @Test
    void clear_reservedDay_leavesOtherDaysAndSources() {
        budget().reserve("jobsch", DAY, 10, 400);
        budget().reserve("jobsch", DAY.plusDays(1), 20, 400);
        budget().reserve("linkedin", DAY, 30, 400);

        budget().clear("jobsch", DAY);

        assertThat(List.of(
                        budget().reserved("jobsch", DAY),
                        budget().reserved("jobsch", DAY.plusDays(1)),
                        budget().reserved("linkedin", DAY)))
                .containsExactly(0, 20, 30);
    }

    @Test
    void reserved_clearedWithoutReservation_isZero() {
        budget().clear("jobsch", DAY);

        assertThat(budget().reserved("jobsch", DAY)).isZero();
    }
}
