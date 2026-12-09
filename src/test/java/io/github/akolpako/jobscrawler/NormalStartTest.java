package io.github.akolpako.jobscrawler;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

class NormalStartTest {

    private static final String TEST_CLASSES = OwnClassesOnlyFilter.classRoot(NormalStartTest.class);

    private static final String TEST_FRAMEWORK = "org.springframework.boot.test.";

    private static ConfigurableApplicationContext server;

    @BeforeAll
    static void startAsTheIdeDoes() {
        SpringApplication application = new SpringApplication(JobsCrawlerApplication.class);
        application.setInitializers(withoutTestFramework(application.getInitializers()));
        server = application.run(
                "--server.port=0", "--spring.mongodb.uri=" + EmbeddedMongo.connectionString("normal_start"));
    }

    private static List<ApplicationContextInitializer<?>> withoutTestFramework(
            Set<ApplicationContextInitializer<?>> initializers) {
        return initializers.stream()
                .filter(NormalStartTest::isNotOfTheTestFramework)
                .toList();
    }

    private static boolean isNotOfTheTestFramework(ApplicationContextInitializer<?> initializer) {
        return !initializer.getClass().getName().startsWith(TEST_FRAMEWORK);
    }

    @AfterAll
    static void stop() {
        server.close();
    }

    @Test
    void beans_withTestClassesOnTheClassPath_noneFromTheTestSources() {
        assertThat(beanClassesFromTestSources()).isEmpty();
    }

    @Test
    void beans_withTestClassesOnTheClassPath_noStandSiteNorStandRoutes() {
        assertThat(server.getBeanDefinitionNames()).doesNotContain("e2eTermsSite", "e2eReset", "e2eData");
    }

    private static List<String> beanClassesFromTestSources() {
        return Arrays.stream(server.getBeanDefinitionNames())
                .map(server::getType)
                .filter(Objects::nonNull)
                .filter(NormalStartTest::fromTestSources)
                .map(Class::getName)
                .toList();
    }

    private static boolean fromTestSources(Class<?> type) {
        String path = type.getName().replace('.', '/') + ".class";
        var url = type.getClassLoader() == null ? null : type.getClassLoader().getResource(path);
        return url != null && url.toString().startsWith(TEST_CLASSES);
    }
}
