package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import java.io.UnsupportedEncodingException;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.Assertions;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

public final class ProblemAssert extends AbstractAssert<ProblemAssert, MvcTestResult> {

    private static final Configuration MISSING_AS_NULL =
            Configuration.defaultConfiguration().addOptions(Option.SUPPRESS_EXCEPTIONS);

    private ProblemAssert(MvcTestResult actual) {
        super(actual, ProblemAssert.class);
    }

    public static ProblemAssert assertThat(MockMvcRequestBuilder request) {
        return new ProblemAssert(request.exchange());
    }

    public static ProblemAssert assertThat(MvcTestResult actual) {
        return new ProblemAssert(actual);
    }

    /** An RFC 9457 problem with this status and exactly this {@code detail}. */
    public ProblemAssert isProblem(HttpStatus status, String detail) {
        isNotNull();
        Assertions.assertThat(actual.getResponse().getStatus())
                .as("status of %s", subject())
                .isEqualTo(status.value());
        Assertions.assertThat(actual.getResponse().getContentType())
                .as("content type of %s", subject())
                .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        Assertions.assertThat(JsonPath.using(MISSING_AS_NULL).parse(body()).<Object>read("$.detail"))
                .as("detail of %s", subject())
                .isEqualTo(detail);
        return this;
    }

    private String body() {
        try {
            return actual.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private String subject() {
        MockHttpServletRequest request = actual.getRequest();
        String query = request.getQueryString();
        String self = request.getMethod() + " " + request.getRequestURI() + (query == null ? "" : "?" + query);
        return descriptionText().isEmpty() ? self : self + " (" + descriptionText() + ")";
    }
}
