package io.github.akolpako.jobscrawler;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.Set;
import java.util.stream.Collectors;

@AnalyzeClasses(packages = "io.github.akolpako.jobscrawler", importOptions = ImportOption.OnlyIncludeTests.class)
class TestArchitectureTest {

    private static final String DOMAIN = "io.github.akolpako.jobscrawler.domain.";
    private static final String FIXTURES = "..jobscrawler.domain.fixture..";
    private static final String FAKES = "..jobscrawler.application.fake..";
    private static final String FIXTURE = "Fixture";
    private static final String PORTS_OUT = "io.github.akolpako.jobscrawler.application.port.out.";

    @ArchTest
    static final ArchRule fixtures_and_fakes_keep_no_static_state = fields().that()
            .areDeclaredInClassesThat()
            .resideInAnyPackage(FIXTURES, FAKES)
            .and()
            .areStatic()
            .should()
            .beFinal()
            .andShould()
            .notHaveRawType(DescribedPredicate.describe(
                    "a counter", type -> type.getPackageName().equals("java.util.concurrent.atomic")))
            .because("a test gets the same data alone and in the whole suite; see docs/testing.md");

    @ArchTest
    static final ArchRule fixtures_are_not_synchronized = methods()
            .that()
            .areDeclaredInClassesThat()
            .resideInAPackage(FIXTURES)
            .should()
            .notHaveModifier(JavaModifier.SYNCHRONIZED)
            .because("a fixture belongs to one test and keeps no shared state; see docs/testing.md");

    @ArchTest
    static final ArchRule only_fakes_implement_ports = noClasses()
            .that()
            .resideOutsideOfPackage(FAKES)
            .should(implementAPortDirectly())
            .because("a test changes one call of a fake by extending its Forwarding* base; see docs/testing.md");

    @ArchTest
    static void types_with_a_fixture_are_built_by_it(JavaClasses classes) {
        Set<String> withFixture = classes.stream()
                .filter(javaClass -> javaClass.getPackageName().endsWith(".domain.fixture"))
                .map(JavaClass::getSimpleName)
                .filter(name -> name.endsWith(FIXTURE))
                .map(name -> name.substring(0, name.length() - FIXTURE.length()))
                .collect(Collectors.toSet());

        noClasses()
                .that()
                .resideOutsideOfPackages(FIXTURES, FAKES)
                .should(buildTypeOrStartRunOutsideItsOwnTest(withFixture))
                .because("test data comes from a fixture; see docs/testing.md")
                .check(classes);
    }

    private static ArchCondition<JavaClass> buildTypeOrStartRunOutsideItsOwnTest(Set<String> withFixture) {
        return new ArchCondition<>("build a type that has a fixture or start a run outside the type's own test") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                javaClass.getAccessesFromSelf().stream()
                        .filter(builds(withFixture))
                        .filter(access -> !isOwnTest(javaClass, access.getTargetOwner()))
                        .forEach(access -> events.add(SimpleConditionEvent.satisfied(access, access.getDescription())));
            }
        };
    }

    private static ArchCondition<JavaClass> implementAPortDirectly() {
        return new ArchCondition<>("implement an outgoing port directly") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                javaClass.getRawInterfaces().stream()
                        .filter(port -> port.getPackageName().startsWith(PORTS_OUT))
                        .forEach(port -> events.add(SimpleConditionEvent.satisfied(
                                javaClass, javaClass.getName() + " implements " + port.getName())));
            }
        };
    }

    private static DescribedPredicate<JavaAccess<?>> builds(Set<String> withFixture) {
        return DescribedPredicate.describe("builds a type with a fixture", access -> {
            JavaClass owner = access.getTargetOwner();
            if (!owner.getPackageName().startsWith(DOMAIN)) {
                return false;
            }
            String type = owner.getSimpleName();
            String name = access.getName();
            return withFixture.contains(type) && name.equals("<init>")
                    || type.equals("Run") && (name.equals("start") || name.equals("startCollect"));
        });
    }

    private static boolean isOwnTest(JavaClass test, JavaClass type) {
        String outer = test.getName().split("\\$")[0];
        return outer.equals(type.getName() + "Test");
    }
}
