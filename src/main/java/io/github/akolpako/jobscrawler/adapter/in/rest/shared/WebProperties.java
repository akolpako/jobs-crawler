package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Bound from {@code jobs.web}.
 *
 * @param allowedOrigins origins allowed besides the server's own loopback origin, such as
 *                       {@code http://jobs.home.lan:8731} when the server is opened by another name; empty by default
 */
@ConfigurationProperties("jobs.web")
record WebProperties(@DefaultValue List<String> allowedOrigins) {

    WebProperties {
        allowedOrigins = List.copyOf(allowedOrigins);
    }
}
