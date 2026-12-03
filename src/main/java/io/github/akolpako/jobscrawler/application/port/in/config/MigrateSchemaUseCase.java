package io.github.akolpako.jobscrawler.application.port.in.config;

/**
 * Brings the database to the schema of this server before anything else reads or writes it. Each step runs once:
 * the database keeps the number of the last one, and one instance runs the steps while the others wait.
 */
public interface MigrateSchemaUseCase {

    /**
     * Runs the steps the database has not gone through, in order, recording the number after each. Does nothing and
     * writes nothing when the database is current. Waits while another instance runs them.
     *
     * @return the schema version the database is at now, this server's
     * @throws IllegalStateException when the database is newer than this server, or another instance did not finish
     *                               the steps within the wait
     */
    int migrate();
}
