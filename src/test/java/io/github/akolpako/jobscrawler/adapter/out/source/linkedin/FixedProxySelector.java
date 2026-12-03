package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.io.IOException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.List;

/** Picks the same proxy for every address, to stand in for {@link ProxySelector#getDefault()}. */
final class FixedProxySelector extends ProxySelector {

    private final Proxy proxy;

    FixedProxySelector(Proxy proxy) {
        this.proxy = proxy;
    }

    @Override
    public List<Proxy> select(URI uri) {
        return List.of(proxy);
    }

    @Override
    public void connectFailed(URI uri, SocketAddress address, IOException failure) {
        throw new IllegalStateException("Proxy failed for " + uri, failure);
    }
}
