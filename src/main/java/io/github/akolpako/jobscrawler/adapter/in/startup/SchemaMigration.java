package io.github.akolpako.jobscrawler.adapter.in.startup;

import io.github.akolpako.jobscrawler.application.port.in.config.MigrateSchemaUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

/**
 * Brings the database to this server's schema while the beans are built: before the indexes, which need what the
 * steps fill, before the web server takes requests and before every other startup task, the preset included. A
 * database newer than the server stops the start.
 */
@Component
class SchemaMigration implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(SchemaMigration.class);

    private final MigrateSchemaUseCase migrate;

    SchemaMigration(MigrateSchemaUseCase migrate) {
        this.migrate = migrate;
    }

    @Override
    public void afterPropertiesSet() {
        log.info("Database at schema {}", migrate.migrate());
    }
}
