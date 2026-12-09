package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.run.RunQueryService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the run journal. */
@Configuration(proxyBeanMethods = false)
class RunUseCaseConfiguration {

    @Bean
    RunQueryService runQueryService(RunRepository runs) {
        return new RunQueryService(runs);
    }
}
