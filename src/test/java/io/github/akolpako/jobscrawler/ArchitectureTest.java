package io.github.akolpako.jobscrawler;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import io.github.akolpako.jobscrawler.domain.shared.Localized;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.NullMarked;
import org.springframework.web.bind.annotation.ExceptionHandler;

@AnalyzeClasses(packages = "io.github.akolpako.jobscrawler", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String DOMAIN = "..jobscrawler.domain..";
    private static final String APPLICATION = "..jobscrawler.application..";
    private static final String INBOUND = "..jobscrawler.adapter.in..";
    private static final String OUTBOUND = "..jobscrawler.adapter.out..";
    private static final String ADAPTERS = "..jobscrawler.adapter..";

    private static final DescribedPredicate<JavaClass> OBJECTS_OF_ONE_CALL = DescribedPredicate.describe(
            "objects of one call, used by its thread only and dropped with it",
            javaClass -> javaClass
                            .getName()
                            .matches(
                                    ".*\\.application\\.collect\\.(CollectProgress|CardIntake|SourceThrottle|PoliteCaller|TextFetch)(\\$.*)?")
                    || javaClass.getName().endsWith(".adapter.out.source.HtmlText$Writer")
                    || javaClass.getName().endsWith(".adapter.out.cv.DocxPart")
                    || javaClass.getName().endsWith(".adapter.in.rest.cv.CvFindingBody$Values")
                    || javaClass.getName().endsWith(".adapter.out.model.anthropic.AnthropicConversation")
                    || javaClass.getName().endsWith(".application.evaluation.BuiltInBriefs"));

    @ArchTest
    static final ArchRule core_does_not_depend_on_frameworks = noClasses()
            .that()
            .resideInAnyPackage(DOMAIN, APPLICATION)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework..", "com.mongodb..", "org.bson..", "jakarta..");

    @ArchTest
    static final ArchRule hexagonal_layers = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .withOptionalLayers(true)
            .layer("Domain")
            .definedBy(DOMAIN)
            .layer("Application")
            .definedBy(APPLICATION)
            .layer("Inbound adapters")
            .definedBy(INBOUND)
            .layer("Outbound adapters")
            .definedBy(OUTBOUND)
            .whereLayer("Inbound adapters")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Outbound adapters")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Application")
            .mayOnlyBeAccessedByLayers("Inbound adapters", "Outbound adapters")
            .whereLayer("Domain")
            .mayOnlyBeAccessedByLayers("Application", "Inbound adapters", "Outbound adapters");

    @ArchTest
    static final ArchRule every_package_is_null_marked = classes()
            .should(ArchCondition.from(DescribedPredicate.<JavaClass>describe(
                    "reside in a package annotated with @NullMarked",
                    javaClass -> javaClass.getPackage().isAnnotatedWith(NullMarked.class))))
            .because("parameters and return values are non-null unless marked @Nullable; see CONTRIBUTING.md");

    @ArchTest
    static final ArchRule beans_have_only_final_fields = fields().that()
            .areDeclaredInClassesThat()
            .resideInAnyPackage(APPLICATION, ADAPTERS)
            .and()
            .areDeclaredInClassesThat(DescribedPredicate.not(OBJECTS_OF_ONE_CALL))
            .and()
            .areNotStatic()
            .should()
            .beFinal()
            .because("several instances share one database, so a bean keeps nothing between calls;"
                    + " see CONTRIBUTING.md \"State\"");

    @ArchTest
    static final ArchRule nothing_is_synchronized = methods()
            .that()
            .areDeclaredInClassesThat()
            .resideInAnyPackage(APPLICATION, ADAPTERS)
            .should()
            .notHaveModifier(JavaModifier.SYNCHRONIZED)
            .because("several instances share one database, so a bean keeps nothing between calls;"
                    + " see CONTRIBUTING.md \"State\"");

    @ArchTest
    static final ArchRule domain_resources_are_free_of_cycles = resourcesOf("..jobscrawler.domain.(*)..");

    @ArchTest
    static final ArchRule use_case_resources_are_free_of_cycles = resourcesOf("..jobscrawler.application.(*)..");

    @ArchTest
    static final ArchRule inbound_port_resources_are_free_of_cycles =
            resourcesOf("..jobscrawler.application.port.in.(*)..");

    @ArchTest
    static final ArchRule outbound_port_resources_are_free_of_cycles =
            resourcesOf("..jobscrawler.application.port.out.(*)..");

    @ArchTest
    static final ArchRule rest_resources_are_free_of_cycles = resourcesOf("..jobscrawler.adapter.in.rest.(*)..");

    @ArchTest
    static final ArchRule mcp_resources_are_free_of_cycles = resourcesOf("..jobscrawler.adapter.in.mcp.(*)..");

    @ArchTest
    static final ArchRule inbound_adapters_have_no_public_nested_types = classes()
            .that()
            .resideInAPackage(INBOUND)
            .and()
            .areNestedClasses()
            .should()
            .notBePublic()
            .because("a view or body that another class uses lives in its own file; see CONTRIBUTING.md \"Design\"");

    @ArchTest
    static final ArchRule rest_records_have_unique_simple_names = classes()
            .that()
            .resideInAPackage("..jobscrawler.adapter.in.rest..")
            .and()
            .areRecords()
            .should(haveASimpleNameNoOtherHas())
            .because("the OpenAPI document of the API names a schema by the simple name of its record");

    @ArchTest
    static final ArchRule rest_answers_only_localized_refusals = methods()
            .that()
            .areDeclaredInClassesThat()
            .haveSimpleName("RestExceptionHandler")
            .and()
            .areAnnotatedWith(ExceptionHandler.class)
            .should(handleLocalizedOrAnyException())
            .because("a refusal reaches the client in the main language; see CONTRIBUTING.md \"Design\"");

    @ArchTest
    static final ArchRule mcp_answers_only_localized_refusals = classes()
            .that()
            .haveSimpleName("ToolResults")
            .should(catchLocalizedOrAnyRuntimeException())
            .because("a refusal reaches the agent in the main language; see CONTRIBUTING.md \"Design\"");

    /** Each layer splits into packages by resource; within a layer they depend on each other one way only. */
    private static ArchRule resourcesOf(String pattern) {
        return slices().matching(pattern)
                .should()
                .beFreeOfCycles()
                .because("a resource of a layer is a package; see CONTRIBUTING.md \"Design\"");
    }

    private static ArchCondition<JavaClass> haveASimpleNameNoOtherHas() {
        return new ArchCondition<>("have a simple name no other of them has") {
            private Map<String, Long> counts = Map.of();

            @Override
            public void init(Collection<JavaClass> all) {
                counts = all.stream().collect(Collectors.groupingBy(JavaClass::getSimpleName, Collectors.counting()));
            }

            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                if (counts.getOrDefault(javaClass.getSimpleName(), 0L) > 1) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass, javaClass.getName() + " shares its simple name with another record"));
                }
            }
        };
    }

    private static ArchCondition<JavaMethod> handleLocalizedOrAnyException() {
        return new ArchCondition<>("handle only exceptions that are Localized, or any exception as a fault") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                Arrays.stream(method.getAnnotationOfType(ExceptionHandler.class).value())
                        .filter(handled -> handled != Exception.class && !Localized.class.isAssignableFrom(handled))
                        .forEach(handled -> events.add(SimpleConditionEvent.violated(
                                method, method.getFullName() + " answers " + handled.getName() + ", not Localized")));
            }
        };
    }

    private static ArchCondition<JavaClass> catchLocalizedOrAnyRuntimeException() {
        return new ArchCondition<>("catch only exceptions that are Localized, or any runtime exception as a fault") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                javaClass.getCodeUnits().stream()
                        .flatMap(unit -> unit.getTryCatchBlocks().stream())
                        .flatMap(block -> block.getCaughtThrowables().stream())
                        .filter(caught -> !caught.isEquivalentTo(RuntimeException.class)
                                && !caught.isAssignableTo(Localized.class))
                        .forEach(caught -> events.add(SimpleConditionEvent.violated(
                                javaClass, javaClass.getName() + " answers " + caught.getName() + ", not Localized")));
            }
        };
    }
}
