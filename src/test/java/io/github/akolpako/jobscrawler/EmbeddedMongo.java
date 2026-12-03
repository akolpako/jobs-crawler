package io.github.akolpako.jobscrawler;

import com.mongodb.ConnectionString;
import de.flapdoodle.commons.reverse.TransitionWalker;
import de.flapdoodle.commons.reverse.transitions.Start;
import de.flapdoodle.embed.mongo.commands.ServerAddress;
import de.flapdoodle.embed.mongo.distribution.Version;
import de.flapdoodle.embed.mongo.transitions.Mongod;
import de.flapdoodle.embed.mongo.transitions.RunningMongodProcess;
import de.flapdoodle.embed.process.io.ProcessOutput;

/**
 * One embedded MongoDB for the whole test run, without Docker.
 *
 * <p>The server starts on first use and stops when the JVM exits. Every Spring context that imports
 * {@link EmbeddedMongoConfiguration} connects to it; {@link CleanEmbeddedMongo} empties its
 * collections before each test. The first run downloads the MongoDB binaries to {@code ~/.embedmongo}.
 */
final class EmbeddedMongo {

    static final String DATABASE = "jobs";

    private EmbeddedMongo() {}

    static ConnectionString connectionString() {
        return ServerStartedOnFirstUse.CONNECTION;
    }

    /** The same server, another database: each server of the parallel e2e tests keeps its data apart. */
    static ConnectionString connectionString(String database) {
        ConnectionString shared = connectionString();
        return new ConnectionString("mongodb://" + shared.getHosts().getFirst() + "/" + database);
    }

    private static ConnectionString start() {
        TransitionWalker.ReachedState<RunningMongodProcess> mongod = Mongod.instance()
                .withProcessOutput(Start.to(ProcessOutput.class).initializedWith(ProcessOutput.silent()))
                .start(Version.Main.V8_0);
        Runtime.getRuntime().addShutdownHook(new Thread(mongod::close, "embedded-mongo-stop"));
        ServerAddress address = mongod.current().getServerAddress();
        return new ConnectionString("mongodb://" + address.getHost() + ":" + address.getPort() + "/" + DATABASE);
    }

    private static final class ServerStartedOnFirstUse {

        private static final ConnectionString CONNECTION = start();
    }
}
