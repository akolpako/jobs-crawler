package io.github.akolpako.jobscrawler;

import com.mongodb.ConnectionString;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The servers of the parallel end-to-end tests ({@code ui/playwright.config.ts}), started in a container by
 * {@code ui/e2e/run-in-docker.sh}: one {@link E2eServer} per Playwright worker in one JVM, worker {@code i} on
 * port {@link #FIRST_PORT}{@code  + i} with its own database {@code e2e_i} on the MongoDB server of the containers,
 * so a reset by one worker leaves the others' data alone. Each server also serves the UI built into the folder of
 * the second argument, so no UI dev server runs per worker.
 *
 * <p>Arguments: the number of workers, the folder of the built UI and the MongoDB server on the loopback without a
 * database ({@code mongodb://127.0.0.1:27017}).
 */
public final class E2eWorkers {

    static final int FIRST_PORT = 8101;
    static final int MAX_WORKERS = 16;

    private E2eWorkers() {}

    public static void main(String[] args) {
        if (args.length != 3) {
            throw new IllegalArgumentException("Arguments: <workers> <folder of the built UI> <MongoDB server>");
        }
        int workers = Integer.parseInt(args[0]);
        if (workers < 1 || workers > MAX_WORKERS) {
            throw new IllegalArgumentException("Workers must be 1 to " + MAX_WORKERS + ", not " + workers);
        }
        Path ui = Path.of(args[1]).toAbsolutePath().normalize();
        if (!Files.isRegularFile(ui.resolve("index.html"))) {
            throw new IllegalArgumentException("No built UI in " + ui);
        }
        ConnectionString mongo = new ConnectionString(args[2]);
        if (mongo.getDatabase() != null) {
            throw new IllegalArgumentException("The MongoDB server without a database, not " + args[2]);
        }
        String hosts = String.join(",", mongo.getHosts());
        for (int worker = 0; worker < workers; worker++) {
            E2eServer.startOnMongo(
                    E2eServer.DEAD_END,
                    "--server.port=" + (FIRST_PORT + worker),
                    // The ports published by the container arrive at its own address, not at its loopback.
                    "--server.address=0.0.0.0",
                    "--jobs.preset=presets/example",
                    "--spring.mongodb.uri=mongodb://" + hosts + "/e2e_" + worker,
                    "--spring.web.resources.static-locations=file:" + ui + "/");
        }
    }
}
