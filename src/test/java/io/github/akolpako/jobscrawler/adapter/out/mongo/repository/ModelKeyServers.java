package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.MasterKeyFile;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.SecretCipher;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.SecretProperties;
import java.nio.file.Path;
import org.springframework.data.mongodb.core.MongoOperations;

/** The key repositories of servers that share a database and may differ in their master key file. */
public final class ModelKeyServers {

    private ModelKeyServers() {}

    public static MongoProviderAccessRepository withMasterKey(MongoOperations mongo, Path file) {
        return new MongoProviderAccessRepository(
                mongo, new SecretCipher(new MasterKeyFile(new SecretProperties(file))));
    }
}
