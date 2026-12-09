package io.github.akolpako.jobscrawler.adapter.out.mongo;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** The clock of {@link MongoSliceTest}: adapters that stamp a time stamp this one. */
@TestConfiguration(proxyBeanMethods = false)
public class SliceClock {

    public static final Instant NOW = Instant.parse("2026-11-24T08:00:00Z");

    @Bean
    Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }
}
