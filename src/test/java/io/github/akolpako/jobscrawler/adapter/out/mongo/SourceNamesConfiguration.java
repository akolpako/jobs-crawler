package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.application.port.out.collect.SourceNames;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Names every source after its id with {@code " site"}, so that a test tells the name from the id. */
@TestConfiguration(proxyBeanMethods = false)
public class SourceNamesConfiguration {

    @Bean
    SourceNames sourceNames() {
        return source -> source + " site";
    }
}
