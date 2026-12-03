package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.net.ProxySelector;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;

/**
 * Base of the tests that run the real curl-impersonate against loopback servers: closes every server a test opened
 * and puts back the default {@link ProxySelector} a test replaced.
 */
abstract class LoopbackTransportTest {

    private final ProxySelector originalSelector = ProxySelector.getDefault();
    private final List<AutoCloseable> opened = new ArrayList<>();

    /** Registers a server to be closed after the test, in reverse order of opening. */
    <T extends AutoCloseable> T opened(T server) {
        opened.add(server);
        return server;
    }

    @AfterEach
    void closeServers() throws Exception {
        for (AutoCloseable server : opened.reversed()) {
            server.close();
        }
    }

    @AfterEach
    void restoreProxySelector() {
        ProxySelector.setDefault(originalSelector);
    }
}
