package io.github.akolpako.jobscrawler.adapter.out.mongo.schema;

import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoProviderAccessRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Says at the start that a stored key of a provider cannot be read, after the master key was lost or replaced. The
 * server keeps no state between calls, so this is the one place that warns: a key lost while the server runs is
 * reported at the next start.
 */
@Component
class UnreadableKeyWarning implements ApplicationRunner {

    private final MongoProviderAccessRepository keys;

    UnreadableKeyWarning(MongoProviderAccessRepository keys) {
        this.keys = keys;
    }

    @Override
    public void run(ApplicationArguments args) {
        keys.warnOfUnreadableKeys();
    }
}
