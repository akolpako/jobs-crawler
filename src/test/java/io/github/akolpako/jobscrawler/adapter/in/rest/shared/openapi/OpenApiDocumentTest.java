package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest(
        properties = {
            "springdoc.api-docs.enabled=true",
            "springdoc.packages-to-scan=io.github.akolpako.jobscrawler.adapter.in.rest",
            "springdoc.paths-to-match=/api/**",
            "springdoc.default-flat-param-object=true",
            "springdoc.default-produces-media-type=application/json",
            "springdoc.writer-with-order-by-keys=true"
        })
@AutoConfigureMockMvc
@Import({EmbeddedMongoConfiguration.class, OpenApiConfiguration.class})
class OpenApiDocumentTest {

    private static final Path DOCUMENT = Path.of("api", "openapi.yaml");
    private static final String STALE =
            "api/openapi.yaml differs from what the server describes: run scripts/openapi.sh";
    private static final String PROBLEM = "#/components/schemas/ProblemDetail";

    @Autowired
    private MockMvcTester mvc;

    @Test
    void document_sameAsServer_fileUnchanged() throws IOException {
        String described = yaml();

        String written = writeWhenAsked(described);

        assertThat(written).as(STALE).isEqualTo(described);
    }

    @Test
    void paths_onlyTheRestApi() {
        Map<String, Object> paths = json().read("$.paths");

        assertThat(paths)
                .hasSize(54)
                .allSatisfy((path, item) -> assertThat(path).startsWith("/api/"));
    }

    @Test
    void servers_none() {
        Map<String, Object> document = json().read("$");

        assertThat(document).doesNotContainKey("servers");
    }

    @Test
    void operationIds_withoutCounterSuffix() {
        List<String> ids = json().read("$.paths.*.*.operationId");

        assertThat(ids).hasSize(66).doesNotHaveDuplicates().noneMatch(id -> id.matches(".*_\\d+$"));
    }

    @Test
    void schemas_withNonNullProperties_haveRequired() {
        Map<String, Map<String, Object>> schemas = json().read("$.components.schemas");

        assertThat(withoutRequired(schemas)).isEmpty();
    }

    @Test
    void responseField_nullable_requiredAndNull() {
        DocumentContext json = json();

        assertThat(json.<List<String>>read("$.components.schemas.VacancyDetailResponse.properties.company.type"))
                .containsExactly("string", "null");
        assertThat(json.<List<String>>read("$.components.schemas.VacancyDetailResponse.required"))
                .contains("company");
    }

    @Test
    void requestField_nullable_optional() {
        Map<String, Object> schema = json().read("$.components.schemas.ApplicationPatchRequest");

        assertThat(schema).containsKey("properties").doesNotContainKey("required");
    }

    @Test
    void queryParameters_notNullable() {
        List<Object> types = json().read("$.paths.*.*.parameters[?(@.in == 'query')].schema.type");

        assertThat(types).isNotEmpty().noneMatch(type -> type instanceof List<?> list && list.contains("null"));
    }

    @Test
    void vacancyStatus_allConstantsInLowerCase() {
        List<String> keys = json().read("$.components.schemas.VacancyStatus.enum");

        assertThat(keys)
                .containsExactly(
                        "discovered",
                        "title_rejected",
                        "fetched",
                        "passed",
                        "filtered",
                        "new",
                        "shortlisted",
                        "rejected",
                        "preparing",
                        "prepared",
                        "applied",
                        "closed",
                        "merged");
    }

    @Test
    void cvCheckMethod_explicitKeys() {
        List<String> keys = json().read("$.components.schemas.CvCheckBody.properties.method.enum");

        assertThat(keys).containsExactly("resume_matcher", "keywords");
    }

    @Test
    void leaseAndFilterStep_shareStepSchema() {
        DocumentContext json = json();

        assertThat(List.<String>of(
                        json.read("$.components.schemas.LeaseBody.properties.step['$ref']"),
                        json.read("$.components.schemas.FilterBody.properties.step['$ref']")))
                .containsOnly("#/components/schemas/FilterResultStep");
    }

    @Test
    void enums_lowerCaseKeys() {
        List<String> keys = json().read("$..enum[*]");

        assertThat(keys).isNotEmpty().allMatch(key -> key.matches("[a-z0-9_]+"));
    }

    @Test
    void problemDetail_requiresStatusOnly() {
        List<String> required = json().read("$.components.schemas.ProblemDetail.required");

        assertThat(required).containsExactly("status");
    }

    @Test
    void everyOperation_errorsAreProblems() {
        DocumentContext json = json();

        List<String> clientErrors =
                json.read("$.paths.*.*.responses.4XX.content['application/problem+json'].schema['$ref']");
        List<String> serverErrors =
                json.read("$.paths.*.*.responses.5XX.content['application/problem+json'].schema['$ref']");

        assertThat(clientErrors).hasSize(66).containsOnly(PROBLEM);
        assertThat(serverErrors).hasSize(66).containsOnly(PROBLEM);
    }

    @Test
    void review_clientErrorIsProblem() {
        String ref = json().read(
                        "$.paths['/api/review'].get.responses.4XX.content['application/problem+json'].schema['$ref']");

        assertThat(ref).isEqualTo(PROBLEM);
    }

    @Test
    void logo_png() {
        Map<String, Object> schema =
                json().read("$.paths['/api/companies/{id}/logo'].get.responses.200.content['image/png'].schema");

        assertThat(schema).containsEntry("type", "string").containsEntry("format", "binary");
    }

    @Test
    void export_scopeKeysAndZip() {
        DocumentContext json = json();

        assertThat(json.<List<String>>read(
                        "$.paths['/api/export'].get.parameters[?(@.name == 'scope')].schema.enum[*]"))
                .containsExactly("config", "full");
        assertThat(json.<Map<String, Object>>read("$.paths['/api/export'].get.responses.200.content"))
                .containsOnlyKeys("application/zip");
    }

    @Test
    void imports_requiredZipBody() {
        DocumentContext json = json();

        assertThat(json.<List<Boolean>>read("$.paths['/api/import','/api/import/preview'].post.requestBody.required"))
                .containsExactly(true, true);
        assertThat(
                        json.<List<String>>read(
                                "$.paths['/api/import','/api/import/preview'].post.requestBody.content['application/zip'].schema.format"))
                .containsExactly("binary", "binary");
    }

    @Test
    void registerApplication_okOrCreated() {
        Map<String, Object> responses = json().read("$.paths['/api/applications'].post.responses");

        assertThat(responses).containsKeys("200", "201");
    }

    @Test
    void deletePlace_noContent() {
        Map<String, Object> responses = json().read("$.paths['/api/places/{id}'].delete.responses");

        assertThat(responses).containsOnlyKeys("204", "4XX", "5XX");
    }

    @Test
    void loadTowns_accepted() {
        Map<String, Object> responses = json().read("$.paths['/api/places/{id}/towns'].post.responses");

        assertThat(responses).containsOnlyKeys("202", "4XX", "5XX");
    }

    @Test
    void runs_itemsStartsOrRuns() {
        List<String> refs =
                json().read("$.components.schemas.PageResponseObject.properties.items.items.oneOf[*]['$ref']");

        assertThat(refs).containsExactly("#/components/schemas/LaunchResponse", "#/components/schemas/RunResponse");
    }

    private String yaml() {
        return body("/v3/api-docs.yaml");
    }

    private DocumentContext json() {
        return JsonPath.parse(body("/v3/api-docs"));
    }

    private String body(String uri) {
        return new String(mvc.get().uri(uri).exchange().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    /** Writes the document only with {@code -Dopenapi.update=true}; answers what the file then holds. */
    private static String writeWhenAsked(String described) throws IOException {
        if (Boolean.getBoolean("openapi.update")) {
            Files.createDirectories(DOCUMENT.getParent());
            Files.writeString(DOCUMENT, described);
        }
        return Files.exists(DOCUMENT) ? Files.readString(DOCUMENT) : "";
    }

    private static List<String> withoutRequired(Map<String, Map<String, Object>> schemas) {
        return schemas.entrySet().stream()
                .filter(schema -> schema.getValue().get("properties") instanceof Map<?, ?> properties
                        && properties.values().stream().anyMatch(OpenApiDocumentTest::isNonNull)
                        && !(schema.getValue().get("required") instanceof List<?> required && !required.isEmpty()))
                .map(Map.Entry::getKey)
                .toList();
    }

    private static boolean isNonNull(Object property) {
        return property instanceof Map<?, ?> schema
                && !(schema.get("type") instanceof List<?> types && types.contains("null"))
                && !(schema.get("oneOf") instanceof List<?> options
                        && options.toString().contains("type=null"))
                && (schema.containsKey("type") || schema.containsKey("$ref"));
    }
}
