package io.github.akolpako.jobscrawler.adapter.in.scheduler;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ServerScheduleConfiguration {

    /** Asks for the scheduler itself, so only its condition decides. */
    @Bean
    ServerSchedule serverSchedule(ObjectProvider<CollectScheduler> scheduler) {
        return () -> scheduler.getIfAvailable() != null;
    }
}
