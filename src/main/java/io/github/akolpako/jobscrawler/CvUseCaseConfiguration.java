package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.cv.CvCheckService;
import io.github.akolpako.jobscrawler.application.cv.CvService;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvDictionaries;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReader;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.cv.CvChecks;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The beans of the CV the user uploads. */
@Configuration(proxyBeanMethods = false)
class CvUseCaseConfiguration {

    @Bean
    CvService cvService(CvRepository records, CvFileStore files, CvReader reader, Clock clock) {
        return new CvService(records, files, reader, clock);
    }

    @Bean
    CvCheckService cvCheckService(CvDictionaries dictionaries, CvRepository records, VacancyRepository vacancies) {
        return new CvCheckService(new CvChecks(dictionaries.sections()), records, vacancies);
    }
}
