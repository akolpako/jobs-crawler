package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Gives every mock request the {@code Host} a client sends, {@code localhost}, unless the test sets another:
 * {@code MockMvc} sends none, and {@link OriginFilter} refuses such a request. Every context with {@code MockMvc} takes
 * it from {@code AutoConfigureMockMvc.imports}.
 */
@TestConfiguration(proxyBeanMethods = false)
class LocalhostRequests {

    @Bean
    MockMvcBuilderCustomizer localhost() {
        return builder -> builder.defaultRequest(MockMvcRequestBuilders.get("/").header(HttpHeaders.HOST, "localhost"));
    }
}
