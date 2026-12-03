package io.github.akolpako.jobscrawler;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Lets the JVM reach only its own machine: a connection to {@code localhost} or a loopback address goes direct,
 * any other goes to a dead end on the loopback instead, so it fails without leaving the machine. The host is
 * judged by its name or literal address and never resolved, so not even a DNS query goes out. The JDK
 * {@code HttpClient} and {@code java.net.Socket} ask the default selector, so the {@code RestClient} on the JDK
 * client and the download of town files are covered.
 */
final class LoopbackOnlyProxySelector extends ProxySelector {

    private final List<Proxy> deadEndHttp;
    private final List<Proxy> deadEndSocks;

    LoopbackOnlyProxySelector(InetSocketAddress deadEnd) {
        Objects.requireNonNull(deadEnd, "deadEnd");
        if (!deadEnd.getAddress().isLoopbackAddress()) {
            throw new IllegalArgumentException("the dead end must be on the loopback, not " + deadEnd);
        }
        this.deadEndHttp = List.of(new Proxy(Proxy.Type.HTTP, deadEnd));
        this.deadEndSocks = List.of(new Proxy(Proxy.Type.SOCKS, deadEnd));
    }

    @Override
    public List<Proxy> select(URI uri) {
        Objects.requireNonNull(uri, "uri");
        if (isLoopback(uri.getHost())) {
            return List.of(Proxy.NO_PROXY);
        }
        return "socket".equalsIgnoreCase(uri.getScheme()) ? deadEndSocks : deadEndHttp;
    }

    @Override
    public void connectFailed(URI uri, SocketAddress address, IOException failure) {
        // A failure at the dead end is the purpose of this selector: there is no other proxy to try.
    }

    private static boolean isLoopback(String host) {
        if (host == null) {
            return false;
        }
        String name = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(name)) {
            return true;
        }
        String literal = name.startsWith("[") && name.endsWith("]") ? name.substring(1, name.length() - 1) : name;
        try {
            return InetAddress.ofLiteral(literal).isLoopbackAddress();
        } catch (IllegalArgumentException notAnAddress) {
            return false;
        }
    }
}
