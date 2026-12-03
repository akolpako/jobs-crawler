package io.github.akolpako.jobscrawler;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(EmbeddedMongoConfiguration.class)
class JobsCrawlerApplicationTest {

    @Test
    void contextLoads() {}
}
