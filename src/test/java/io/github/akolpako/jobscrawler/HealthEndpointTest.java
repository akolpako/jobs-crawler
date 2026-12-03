package io.github.akolpako.jobscrawler;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedMongoConfiguration.class)
class HealthEndpointTest {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void health_mongoAnswers_upWithMongoOnly() {
        var result = mvc.get().uri("/actuator/health").exchange();

        assertThat(result).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"status": "UP", "components": {"mongo": {"status": "UP"}}}""");
        assertThat(result).bodyJson().extractingPath("$.components").asMap().containsOnlyKeys("mongo");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/info", "/actuator/env", "/actuator/beans", "/actuator/metrics"})
    void otherEndpoint_notExposed_notFound(String path) {
        var result = mvc.get().uri(path).exchange();

        assertThat(result).hasStatus4xxClientError();
    }
}
