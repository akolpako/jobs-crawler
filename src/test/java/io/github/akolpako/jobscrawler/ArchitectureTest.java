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
import io.github.akolpako.jobscrawler.application.model.TaskModels;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.shared.Localized;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.ApplicationRunner;
import org.springframework.web.bind.annotation.ExceptionHandler;

@AnalyzeClasses(packages = "io.github.akolpako.jobscrawler", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String DOMAIN = "..jobscrawler.domain..";
    private static final String APPLICATION = "..jobscrawler.application..";
    private static final String INBOUND = "..jobscrawler.adapter.in..";
    private static final String OUTBOUND = "..jobscrawler.adapter.out..";
    private static final String ADAPTERS = "..jobscrawler.adapter..";
    private static final String MONGO = "..jobscrawler.adapter.out.mongo..";
    private static final String MONGO_DOCUMENTS = "..jobscrawler.adapter.out.mongo";
    private static final String MONGO_SECRETS = "..jobscrawler.adapter.out.mongo.secret";
    private static final String MONGO_REPOSITORIES = "..jobscrawler.adapter.out.mongo.repository";
    private static final String MONGO_LOCKS = "..jobscrawler.adapter.out.mongo.lock";
    private static final String MONGO_SCHEMA = "..jobscrawler.adapter.out.mongo.schema";
    private static final String MONGO_ARCHIVE = "..jobscrawler.adapter.out.mongo.archive";
    private static final String WIRING = "..jobscrawler.wiring";

    private static final DescribedPredicate<JavaClass> OBJECTS_OF_ONE_CALL = DescribedPredicate.describe(
            "objects of one call, used by its thread only and dropped with it",
            javaClass -> javaClass
                            .getName()
                            .matches(
                                    ".*\\.application\\.collect\\.(CollectProgress|CardIntake|CardBudget|ActiveFilter|SourceThrottle|PoliteCaller|RequestLog|TextFetch)(\\$.*)?")
                    || javaClass.getName().endsWith(".adapter.out.source.HtmlText$Writer")
                    || javaClass.getName().endsWith(".adapter.out.cv.DocxPart")
                    || javaClass.getName().endsWith(".adapter.in.rest.cv.CvFindingBody$Values")
                    || javaClass.getName().endsWith(".adapter.out.model.anthropic.AnthropicConversation")
                    || javaClass.getName().endsWith(".application.evaluation.BuiltInBriefs")
                    || javaClass.getName().endsWith(".application.evaluation.BuiltInTranslations")
                    || javaClass.getName().endsWith(".application.evaluation.OpenVacancies")
                    || javaClass.getName().endsWith(".application.evaluation.RejectionCheck")
                    || javaClass.getName().endsWith(".application.evaluation.calls.BatchCalls"));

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
            .because("parameters and return values are non-null unless marked @Nullable; see docs/code-style.md");

    @ArchTest
    static final ArchRule use_case_beans_are_declared_in_wiring = classes()
            .that()
            .haveSimpleNameEndingWith("UseCaseConfiguration")
            .should()
            .resideInAPackage(WIRING)
            .because("the beans of the use cases are declared in wiring; see docs/architecture.md");

    @ArchTest
    static final ArchRule wiring_assembles_only_the_core = noClasses()
            .that()
            .resideInAPackage(WIRING)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(ADAPTERS)
            .because("wiring assembles the use cases from application and domain; see docs/architecture.md");

    @ArchTest
    static final ArchRule nothing_depends_on_wiring = noClasses()
            .that()
            .resideOutsideOfPackage(WIRING)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(WIRING)
            .because("only the component scan finds the configurations; see docs/architecture.md");

    @ArchTest
    static final ArchRule only_task_models_picks_a_model = noClasses()
            .that()
            .resideInAPackage(APPLICATION)
            .and()
            .doNotHaveFullyQualifiedName(TaskModels.class.getName())
            .and()
            .doNotHaveSimpleName("PairSettings")
            .should()
            .callMethod(ModelTable.class, "tier", ModelTier.class)
            .orShould()
            .callMethod(ModelChoice.Manual.class, "smallModel")
            .orShould()
            .callMethod(ModelChoice.Manual.class, "largeModel")
            .because("the model of a task comes from TaskModels; see docs/architecture.md");

    @ArchTest
    static final ArchRule beans_have_only_final_fields = fields().that()
            .areDeclaredInClassesThat()
            .resideInAnyPackage(APPLICATION, ADAPTERS, WIRING)
            .and()
            .areDeclaredInClassesThat(DescribedPredicate.not(OBJECTS_OF_ONE_CALL))
            .and()
            .areNotStatic()
            .should()
            .beFinal()
            .because("several instances share one database, so a bean keeps nothing between calls;"
                    + " see docs/code-style.md \"State\"");

    @ArchTest
    static final ArchRule nothing_is_synchronized = methods()
            .that()
            .areDeclaredInClassesThat()
            .resideInAnyPackage(APPLICATION, ADAPTERS, WIRING)
            .should()
            .notHaveModifier(JavaModifier.SYNCHRONIZED)
            .because("several instances share one database, so a bean keeps nothing between calls;"
                    + " see docs/code-style.md \"State\"");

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
    static final ArchRule domain_packages_are_free_of_cycles = packagesOf("..jobscrawler.domain.(**)");

    @ArchTest
    static final ArchRule rest_packages_are_free_of_cycles = packagesOf("..jobscrawler.adapter.in.rest.(**)");

    @ArchTest
    static final ArchRule inbound_adapters_have_no_public_nested_types = classes()
            .that()
            .resideInAPackage(INBOUND)
            .and()
            .areNestedClasses()
            .should()
            .notBePublic()
            .because("a view or body that another class uses lives in its own file; see docs/code-style.md \"Design\"");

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
            .because("a refusal reaches the client in the main language; see docs/code-style.md \"Refusals\"");

    @ArchTest
    static final ArchRule mcp_answers_only_localized_refusals = classes()
            .that()
            .haveSimpleName("ToolResults")
            .should(catchLocalizedOrAnyRuntimeException())
            .because("a refusal reaches the agent in the main language; see docs/code-style.md \"Refusals\"");

    @ArchTest
    static final ArchRule only_the_mongo_adapter_uses_its_classes = noClasses()
            .that()
            .resideOutsideOfPackage(MONGO)
            .should()
            .dependOnClassesThat()
            .resideInAPackage(MONGO)
            .because("the documents and beans of the Mongo adapter are public only for its own parts;"
                    + " see docs/architecture.md");

    @ArchTest
    static final ArchRule mongo_parts_depend_one_way = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Documents")
            .definedBy(MONGO_DOCUMENTS)
            .layer("Secrets")
            .definedBy(MONGO_SECRETS)
            .layer("Repositories")
            .definedBy(MONGO_REPOSITORIES)
            .layer("Locks")
            .definedBy(MONGO_LOCKS)
            .layer("Schema")
            .definedBy(MONGO_SCHEMA)
            .layer("Archive")
            .definedBy(MONGO_ARCHIVE)
            .whereLayer("Archive")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Schema")
            .mayOnlyBeAccessedByLayers("Archive")
            .whereLayer("Locks")
            .mayOnlyBeAccessedByLayers("Schema", "Archive")
            .whereLayer("Repositories")
            .mayOnlyBeAccessedByLayers("Schema", "Archive")
            .whereLayer("Secrets")
            .mayOnlyBeAccessedByLayers("Repositories", "Schema")
            .whereLayer("Documents")
            .mayOnlyBeAccessedByLayers("Secrets", "Repositories", "Schema", "Archive")
            .because("the parts of the Mongo adapter depend one way; see docs/architecture.md");

    @ArchTest
    static final ArchRule the_mongo_package_holds_only_documents = classes()
            .that()
            .resideInAPackage(MONGO_DOCUMENTS)
            .and()
            .areTopLevelClasses()
            .and()
            .doNotHaveSimpleName("package-info")
            .should()
            .haveSimpleNameEndingWith("Document")
            .orShould()
            .haveSimpleName("Keys")
            .because("a class name of a document is stored in _class; readers and writers live in the parts;"
                    + " see docs/architecture.md");

    @ArchTest
    static final ArchRule mongo_classes_live_in_the_part_of_their_kind = classes()
            .that()
            .resideInAPackage(MONGO)
            .and()
            .areTopLevelClasses()
            .should(resideInThePartOfTheirKind())
            .because("the Mongo adapter splits by kind; see docs/architecture.md");

    /** Each layer splits into packages by resource; within a layer they depend on each other one way only. */
    private static ArchRule packagesOf(String pattern) {
        return slices().matching(pattern)
                .should()
                .beFreeOfCycles()
                .because("a package depends on its sub-packages one way; see docs/architecture.md");
    }

    private static ArchRule resourcesOf(String pattern) {
        return slices().matching(pattern)
                .should()
                .beFreeOfCycles()
                .because("a resource of a layer is a package; see docs/code-style.md \"Design\"");
    }

    private static ArchCondition<JavaClass> resideInThePartOfTheirKind() {
        return new ArchCondition<>("reside in the part of the Mongo adapter of their kind") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                String expected = partOf(javaClass);
                if (expected != null && !javaClass.getPackageName().endsWith(expected.substring(1))) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass, javaClass.getName() + " belongs in " + expected.substring(2)));
                }
            }
        };
    }

    /** The package a Mongo class belongs in by what it is; {@code null} for a helper, which no kind places. */
    private static @Nullable String partOf(JavaClass javaClass) {
        if (javaClass.getSimpleName().endsWith("Document")) {
            return MONGO_DOCUMENTS;
        }
        List<String> ports = javaClass.getAllRawInterfaces().stream()
                .filter(port -> port.getPackageName().contains(".application.port.out"))
                .map(JavaClass::getSimpleName)
                .toList();
        if (ports.stream().anyMatch(port -> port.endsWith("Lock"))) {
            return MONGO_LOCKS;
        }
        if (ports.stream().anyMatch(port -> port.contains("Archive"))) {
            return MONGO_ARCHIVE;
        }
        if (ports.contains("SchemaStore")
                || ports.contains("LegacyDocuments")
                || javaClass.isAssignableTo(SmartInitializingSingleton.class)
                || javaClass.isAssignableTo(ApplicationRunner.class)) {
            return MONGO_SCHEMA;
        }
        return ports.isEmpty() ? null : MONGO_REPOSITORIES;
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
