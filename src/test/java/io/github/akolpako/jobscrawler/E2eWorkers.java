package io.github.akolpako.jobscrawler;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The servers of the parallel end-to-end tests ({@code ui/playwright.config.ts}): one {@link E2eServer} per
 * Playwright worker in one JVM, worker {@code i} on port {@link #FIRST_PORT}{@code  + i} with its own database
 * {@code e2e_i} on the shared embedded MongoDB, so a reset by one worker leaves the others' data alone. Each
 * server also serves the UI built into the folder of the second argument, so no UI dev server runs per worker.
 *
 * <p>Arguments: the number of workers and the folder of the built UI. The ports stay clear of the test stand
 * (8091) and of the servers of the owner's machine (8731, 8732).
 */
public final class E2eWorkers {

    static final int FIRST_PORT = 8101;
    static final int MAX_WORKERS = 16;

    private E2eWorkers() {}

    public static void main(String[] args) {
        if (args.length != 2) {
            throw new IllegalArgumentException("Arguments: <workers> <folder of the built UI>");
        }
        int workers = Integer.parseInt(args[0]);
        if (workers < 1 || workers > MAX_WORKERS) {
            throw new IllegalArgumentException("Workers must be 1 to " + MAX_WORKERS + ", not " + workers);
        }
        Path ui = Path.of(args[1]).toAbsolutePath().normalize();
        if (!Files.isRegularFile(ui.resolve("index.html"))) {
            throw new IllegalArgumentException("No built UI in " + ui);
        }
        for (int worker = 0; worker < workers; worker++) {
            E2eServer.start(
                    E2eServer.DEAD_END,
                    "--server.port=" + (FIRST_PORT + worker),
                    "--jobs.preset=presets/example",
                    "--e2e.database=e2e_" + worker,
                    "--spring.web.resources.static-locations=file:" + ui + "/");
        }
    }
}
