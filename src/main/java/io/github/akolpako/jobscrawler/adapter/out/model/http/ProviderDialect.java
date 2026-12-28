package io.github.akolpako.jobscrawler.adapter.out.model.http;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import java.util.Set;
import org.springframework.http.HttpHeaders;

/** What one provider does its own way in an HTTP call. */
public interface ProviderDialect {

    Set<Integer> TEMPORARY = Set.of(500, 502, 503, 504);

    /** The name of the provider in the log and in the text of an exception. */
    String name();

    /** Adds the headers that open the provider to {@code access}, and those every call to it carries. */
    void authorize(HttpHeaders headers, ProviderAccess access);

    /**
     * The failure a refused call ends with. Its text goes to the log and to the user: it names no header and repeats
     * nothing of the request.
     */
    ProviderException failure(Refusal refusal);

    /** Whether the same call may be answered later; a limit of requests (429) always may and is not asked about, and a refusal for billing or of a quota of zero never is. */
    default boolean isTemporary(Refusal refusal) {
        return TEMPORARY.contains(refusal.status());
    }
}
