package io.github.akolpako.jobscrawler.adapter.in.startup;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.adapter.in.scheduler.ServerSchedule;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.convention.TestBean;

@SpringBootTest(properties = {"jobs.preset=presets/example", "spring.main.allow-bean-definition-overriding=true"})
@Import(EmbeddedMongoConfiguration.class)
class ScheduleSwitchIntegrationTest {

    @Autowired
    private ApplicationContext context;

    @TestBean(name = "jobsChSource")
    private FakeVacancySource jobsch;

    static FakeVacancySource jobsch() {
        return new FakeVacancySource("jobsch");
    }

    @Test
    void startup_scheduleNotSwitchedOn_sendsNoRequest() {
        SourceRequestsAssert.assertThat(jobsch).hasNoRequests();
    }

    @Test
    void serverSchedule_scheduleNotSwitchedOn_doesNotRun() {
        assertThat(context.getBean(ServerSchedule.class).runs()).isFalse();
    }

    @Test
    void startup_scheduleNotSwitchedOn_hasNeitherScheduleNorStartupCollection() {
        assertThat(context.getBeanNamesForType(DowntimeCollection.class)).isEmpty();
        assertThat(context.getBeanNamesForAnnotation(org.springframework.scheduling.annotation.EnableScheduling.class))
                .isEmpty();
    }
}
