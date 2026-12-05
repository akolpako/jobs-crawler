package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelCatalog;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;

/**
 * The provider of the end-to-end server ({@code E2eServer}): it answers the check of a key from the key itself and never leaves the
 * machine. The word a key ends with picks the answer, so a test steers it by the key it types:
 *
 * <ul>
 *   <li>{@code …rejected}: the provider refuses the key;
 *   <li>{@code …offline}: the provider cannot be reached;
 *   <li>{@code …fallback}: Sonnet 5.5 is missing, so Balanced and Better take their second choice;
 *   <li>{@code …newmodel}: the usual models and Sonnet 5.7, which the table does not know;
 *   <li>{@code …nomodel}: only Sonnet 5.7;
 *   <li>any other key: Haiku 5.5, Sonnet 5.5, Sonnet 5 and Opus 5.5.
 * </ul>
 */
public final class E2eModelClient implements ModelCatalog {

    private static final OfferedModel HAIKU = offered("claude-haiku-5-5", "Claude Haiku 5.5", "haiku");
    private static final OfferedModel SONNET = offered("claude-sonnet-5-5", "Claude Sonnet 5.5", "sonnet");
    private static final OfferedModel SONNET_OLD = offered("claude-sonnet-5", "Claude Sonnet 5", "sonnet");
    private static final OfferedModel OPUS = offered("claude-opus-5-5", "Claude Opus 5.5", "opus");
    private static final OfferedModel NEW_SONNET = offered("claude-sonnet-5-7", "Claude Sonnet 5.7", "sonnet");

    @Override
    public List<OfferedModel> models(ProviderKind provider, ApiKey key) {
        String value = key.value();
        if (value.endsWith("rejected")) {
            throw new ProviderException(ProviderFailure.KEY_REJECTED, "401 authentication_error (e2e)");
        }
        if (value.endsWith("offline")) {
            throw new ProviderException(ProviderFailure.UNAVAILABLE, "no connection (e2e)");
        }
        if (value.endsWith("fallback")) {
            return List.of(HAIKU, SONNET_OLD, OPUS);
        }
        if (value.endsWith("newmodel")) {
            return List.of(HAIKU, SONNET, SONNET_OLD, OPUS, NEW_SONNET);
        }
        if (value.endsWith("nomodel")) {
            return List.of(NEW_SONNET);
        }
        return List.of(HAIKU, SONNET, SONNET_OLD, OPUS);
    }

    private static OfferedModel offered(String id, String name, String line) {
        return OfferedModelFixture.of(id, name, line).build();
    }
}
