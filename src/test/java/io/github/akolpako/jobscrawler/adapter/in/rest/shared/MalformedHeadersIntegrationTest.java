package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedMongoConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class MalformedHeadersIntegrationTest {

    private static final String QUOTED = "\"application/json, text/event-stream\"";
    private static final String INITIALIZE = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18",\
            "capabilities":{},"clientInfo":{"name":"test","version":"1"}}}""";

    @Autowired
    private MockMvcTester mvc;

    @Test
    void mcp_malformedAccept_badRequestProblemWithoutErrorInLog(CapturedOutput output) {
        MockMvcRequestBuilder request = mvc.post()
                .uri("/mcp")
                .header(HttpHeaders.ACCEPT, QUOTED)
                .contentType(MediaType.APPLICATION_JSON)
                .content(INITIALIZE);

        ProblemAssert.assertThat(request)
                .isProblem(HttpStatus.BAD_REQUEST, "Header Accept does not hold valid media types");
        assertThat(output.getAll()).doesNotContain(" ERROR ", "InvalidMediaTypeException", "\tat ");
    }

    @Test
    void mcp_malformedContentType_badRequestProblemWithoutErrorInLog(CapturedOutput output) {
        MockMvcRequestBuilder request = mvc.post()
                .uri("/mcp")
                .header(HttpHeaders.CONTENT_TYPE, QUOTED)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content(INITIALIZE);

        ProblemAssert.assertThat(request)
                .isProblem(HttpStatus.BAD_REQUEST, "Header Content-Type does not hold valid media types");
        assertThat(output.getAll()).doesNotContain(" ERROR ", "InvalidMediaTypeException", "\tat ");
    }

    @Test
    void rest_malformedAccept_badRequestProblemWithoutErrorInLog(CapturedOutput output) {
        MockMvcRequestBuilder request = mvc.get().uri("/api/vacancies").header(HttpHeaders.ACCEPT, QUOTED);

        ProblemAssert.assertThat(request)
                .isProblem(HttpStatus.BAD_REQUEST, "Header Accept does not hold valid media types");
        assertThat(output.getAll()).doesNotContain(" ERROR ", "InvalidMediaTypeException", "\tat ");
    }

    @Test
    void mcp_validInitialize_answersWithTheServerInfo() {
        var result = mvc.post()
                .uri("/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content(INITIALIZE)
                .exchange();

        assertThat(result)
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.result.serverInfo.name")
                .isEqualTo("jobs");
    }
}
