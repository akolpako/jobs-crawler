package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Tells the browser on every answer that no page may show it in a frame, so a foreign site cannot lay the interface
 * under its own and catch the clicks, and that the declared content type is the true one. Runs before
 * {@link OriginFilter}, whose refusals carry the headers too. {@code X-Frame-Options} is for browsers without
 * {@code frame-ancestors}.
 */
@Component
@Order(BrowserHeadersFilter.ORDER)
class BrowserHeadersFilter extends OncePerRequestFilter {

    static final int ORDER = Ordered.HIGHEST_PRECEDENCE;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Content-Security-Policy", "frame-ancestors 'none'");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("X-Content-Type-Options", "nosniff");
        chain.doFilter(request, response);
    }
}
