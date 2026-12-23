package io.github.akolpako.jobscrawler.adapter.out.source;

import java.io.IOException;
import java.net.InetAddress;
import java.util.Locale;

/**
 * The hosts refused as this machine or its local network, for the requests whose address comes from a site's answer
 * or from the agent. By name or by number only: the name is not looked up, so a test asks no DNS. Not every local
 * host is caught: a name other than the ones listed here passes, a public one that resolves to a local address
 * included, and so do some numeric ranges, IPv6 {@code fd00::/8} among them.
 */
final class LocalHosts {

    private LocalHosts() {}

    /** @param host as {@link java.net.URI#getHost()} gives it, an IPv6 address in brackets */
    static boolean isLocal(String host) {
        String name = host.toLowerCase(Locale.ROOT);
        if (name.equals("localhost")
                || name.endsWith(".localhost")
                || name.endsWith(".local")
                || name.endsWith(".internal")) {
            return true;
        }
        if (!isAddress(name)) {
            return false;
        }
        try {
            InetAddress address = InetAddress.getByName(name);
            return address.isLoopbackAddress()
                    || address.isSiteLocalAddress()
                    || address.isLinkLocalAddress()
                    || address.isAnyLocalAddress()
                    || address.isMulticastAddress();
        } catch (IOException e) {
            return true;
        }
    }

    private static boolean isAddress(String host) {
        return host.startsWith("[") || host.chars().allMatch(c -> c == '.' || Character.isDigit(c));
    }
}
