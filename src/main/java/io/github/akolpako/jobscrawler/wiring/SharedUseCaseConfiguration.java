package io.github.akolpako.jobscrawler.wiring;

import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The clocks of the use cases. The application layer does not know Spring, so its beans are declared here. */
@Configuration(proxyBeanMethods = false)
class SharedUseCaseConfiguration {

    /** The use cases read the time from it; tests replace it. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** The days of the pipeline, in the zone of the settings; the adapters read them as {@code PipelineCalendar}. */
    @Bean
    PipelineClock pipelineClock(SettingsRepository settings, Clock clock) {
        return new PipelineClock(settings, clock);
    }
}
