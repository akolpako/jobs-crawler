package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Gives every web slice the main language of a server without settings, English, unless the test brings its own
 * {@link MainLanguageQuery}: refusals keep their English texts in tests that are not about the language.
 */
@AutoConfiguration
public class EnglishMainLanguage {

    @Bean
    @ConditionalOnMissingBean
    MainLanguageQuery mainLanguage() {
        return new English();
    }

    private static final class English implements MainLanguageQuery {

        @Override
        public MainLanguage mainLanguage() {
            return MainLanguage.EN;
        }
    }
}
