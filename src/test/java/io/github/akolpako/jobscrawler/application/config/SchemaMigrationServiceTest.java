package io.github.akolpako.jobscrawler.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeSchemaStore;
import io.github.akolpako.jobscrawler.application.port.out.config.SchemaStore;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SchemaMigrationServiceTest {

    private static final Sleeper NO_SLEEP = duration -> {};

    private final List<Integer> ran = new ArrayList<>();
    private final List<Duration> sleeps = new ArrayList<>();

    private List<SchemaStep> threeSteps() {
        return List.of(step(1), step(2), step(3));
    }

    private SchemaStep step(int number) {
        return new SchemaStep(number, "step " + number, () -> {
            ran.add(number);
            return 0;
        });
    }

    private SchemaStep failing(int number) {
        return new SchemaStep(number, "step " + number, () -> {
            throw new IllegalStateException("step " + number + " failed");
        });
    }

    private SchemaMigrationService service(SchemaStore store, Sleeper sleeper) {
        return new SchemaMigrationService(store, threeSteps(), sleeper);
    }

    private Sleeper recordingSleeps() {
        return sleeps::add;
    }

    private static void heldByOtherInstance(FakeSchemaStore store) {
        store.tryLock();
    }

    private Sleeper otherInstanceFinishesDuringFirstSleep(FakeSchemaStore store) {
        return duration -> {
            sleeps.add(duration);
            store.record(3);
        };
    }

    @Test
    void migrate_databaseWithoutNumber_runsEveryStepInOrder() {
        FakeSchemaStore store = new FakeSchemaStore();

        int version = service(store, NO_SLEEP).migrate();

        assertThat(version).isEqualTo(3);
        assertThat(ran).containsExactly(1, 2, 3);
        assertThat(store.recorded()).containsExactly(1, 2, 3);
    }

    @Test
    void migrate_databaseAtFirstStep_runsTheLaterOnes() {
        FakeSchemaStore store = new FakeSchemaStore(1);

        service(store, NO_SLEEP).migrate();

        assertThat(ran).containsExactly(2, 3);
    }

    @Test
    void migrate_currentDatabase_runsAndWritesNothing() {
        FakeSchemaStore store = new FakeSchemaStore(3);

        int version = service(store, NO_SLEEP).migrate();

        assertThat(version).isEqualTo(3);
        assertThat(ran).isEmpty();
        assertThat(store.recorded()).isEmpty();
    }

    @Test
    void migrate_databaseNewerThanServer_stops() {
        FakeSchemaStore store = new FakeSchemaStore(4);

        assertThatThrownBy(() -> service(store, NO_SLEEP).migrate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The database is at schema 4, newer than this server's 3; update the server");
        assertThat(ran).isEmpty();
    }

    @Test
    void migrate_stepFails_keepsNumberOfLastStepDoneAndReleasesLock() {
        FakeSchemaStore store = new FakeSchemaStore();
        SchemaMigrationService service =
                new SchemaMigrationService(store, List.of(step(1), failing(2), step(3)), NO_SLEEP);

        assertThatThrownBy(service::migrate).hasMessage("step 2 failed");
        assertThat(store.version()).isEqualTo(1);
        assertThat(store.tryLock()).isPresent();
    }

    @Test
    void migrate_otherInstanceHoldsLock_waitsUntilItFinished() {
        FakeSchemaStore store = new FakeSchemaStore();
        heldByOtherInstance(store);

        int version =
                service(store, otherInstanceFinishesDuringFirstSleep(store)).migrate();

        assertThat(version).isEqualTo(3);
        assertThat(ran).isEmpty();
        assertThat(sleeps).containsExactly(Duration.ofSeconds(1));
    }

    @Test
    void migrate_otherInstanceHoldsLockTooLong_stops() {
        FakeSchemaStore store = new FakeSchemaStore(1);
        heldByOtherInstance(store);

        assertThatThrownBy(() -> service(store, recordingSleeps()).migrate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Another instance holds the schema lock and the database is still at schema 1 of 3 "
                        + "after PT10M");
        assertThat(sleeps).hasSize(600);
    }

    @Test
    void create_gapInNumbers_isRejected() {
        FakeSchemaStore store = new FakeSchemaStore();
        List<SchemaStep> gap = List.of(step(1), step(3));

        assertThatThrownBy(() -> new SchemaMigrationService(store, gap, NO_SLEEP))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Schema step 2 is numbered 3");
    }
}
