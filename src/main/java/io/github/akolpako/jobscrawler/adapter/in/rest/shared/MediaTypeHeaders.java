package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Collections;
import org.springframework.http.HttpHeaders;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Refuses a request whose {@code Accept} or {@code Content-Type} does not parse as media types with a 400, before
 * the handler runs. Code that reads these headers itself, such as the MCP transport, would otherwise fail with a
 * fault of the server, answered with 500 and a stack in the log.
 */
@Component
class MediaTypeHeaders implements HandlerInterceptor, WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        requireMediaTypes(request, HttpHeaders.ACCEPT);
        requireMediaTypes(request, HttpHeaders.CONTENT_TYPE);
        return true;
    }

    private static void requireMediaTypes(HttpServletRequest request, String header) {
        try {
            MediaType.parseMediaTypes(Collections.list(request.getHeaders(header)));
        } catch (InvalidMediaTypeException e) {
            throw new InvalidMediaTypesException(RestRefusal.INVALID_MEDIA_TYPES.with(header));
        }
    }
}
