package io.github.akolpako.jobscrawler;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationExcludeFilter;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * The scan of {@code @SpringBootApplication} plus {@link OwnClassesOnlyFilter}: an IDE puts the test classes on the
 * class path of a normal start, and their configurations (the made-up sites of the test stand, the embedded MongoDB)
 * must not join the server.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ComponentScan(
        excludeFilters = {
            @ComponentScan.Filter(type = FilterType.CUSTOM, classes = TypeExcludeFilter.class),
            @ComponentScan.Filter(type = FilterType.CUSTOM, classes = AutoConfigurationExcludeFilter.class),
            @ComponentScan.Filter(type = FilterType.CUSTOM, classes = OwnClassesOnlyFilter.class)
        })
public class JobsCrawlerApplication {

    static void main(String[] args) {
        SpringApplication.run(JobsCrawlerApplication.class, args);
    }
}
