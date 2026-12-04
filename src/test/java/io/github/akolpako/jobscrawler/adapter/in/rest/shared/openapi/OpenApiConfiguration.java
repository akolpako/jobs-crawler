package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.core.converter.ModelConverter;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.customizers.ParameterCustomizer;
import org.springdoc.core.customizers.ServerBaseUrlCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration(proxyBeanMethods = false)
class OpenApiConfiguration {

    @Bean
    ModelConverter recordSchemas() {
        return new RecordSchemas();
    }

    @Bean
    ParameterCustomizer parameterKeys() {
        return new ParameterKeys();
    }

    @Bean
    OperationCustomizer operationIds() {
        return new OperationIds();
    }

    /** No server: springdoc would name the address of the test, and the document would change with it. */
    @Bean
    ServerBaseUrlCustomizer noServer() {
        return (url, request) -> null;
    }

    @Bean
    OpenApiCustomizer documentCustomizer() {
        return new DocumentCustomizer();
    }
}
