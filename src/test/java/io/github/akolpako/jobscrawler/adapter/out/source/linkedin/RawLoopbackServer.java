package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

/**
 * A loopback server that answers every connection with the same raw bytes and records the head of each request.
 * Over TLS it also records the ALPN protocols the client offered and picks {@code http/1.1}.
 */
final class RawLoopbackServer implements AutoCloseable {

    private final ServerSocket socket;
    private final byte[] answer;
    private final List<String> heads = new CopyOnWriteArrayList<>();
    private final List<List<String>> offeredProtocols = new CopyOnWriteArrayList<>();
    private final Thread acceptor;

    private RawLoopbackServer(ServerSocket socket, byte[] answer) {
        this.socket = socket;
        this.answer = answer.clone();
        this.acceptor = Thread.ofVirtual().start(this::acceptAll);
    }

    /** Plain HTTP on a free loopback port. */
    static RawLoopbackServer http(String answer) throws IOException {
        return http(answer.getBytes(StandardCharsets.ISO_8859_1));
    }

    /** Plain HTTP on a free loopback port, answering bytes that need not be text. */
    static RawLoopbackServer http(byte[] answer) throws IOException {
        return new RawLoopbackServer(new ServerSocket(0, 50, InetAddress.getLoopbackAddress()), answer);
    }

    /** TLS with the certificate of the context on a free loopback port. */
    static RawLoopbackServer tls(SSLContext context, String answer) throws IOException {
        SSLServerSocket server = (SSLServerSocket)
                context.getServerSocketFactory().createServerSocket(0, 50, InetAddress.getLoopbackAddress());
        return new RawLoopbackServer(server, answer.getBytes(StandardCharsets.ISO_8859_1));
    }

    URI uri(String scheme, String path) {
        return URI.create(scheme + "://127.0.0.1:" + socket.getLocalPort() + path);
    }

    int port() {
        return socket.getLocalPort();
    }

    /** The request heads in the order they came, lines joined by {@code \n}. */
    List<String> heads() {
        return List.copyOf(heads);
    }

    /** The ALPN lists of the TLS handshakes, one per connection. */
    List<List<String>> offeredProtocols() {
        return List.copyOf(offeredProtocols);
    }

    private void acceptAll() {
        while (!socket.isClosed()) {
            try (Socket client = socket.accept()) {
                answer(client);
            } catch (IOException e) {
                if (!socket.isClosed()) {
                    throw new UncheckedIOException(e);
                }
            }
        }
    }

    private void answer(Socket client) throws IOException {
        if (client instanceof SSLSocket tls) {
            tls.setHandshakeApplicationProtocolSelector((engine, offered) -> {
                offeredProtocols.add(List.copyOf(offered));
                return "http/1.1";
            });
            tls.startHandshake();
        }
        heads.add(readHead(client.getInputStream()));
        client.getOutputStream().write(answer);
        client.getOutputStream().flush();
        client.shutdownOutput();
    }

    /** Reads up to the blank line that ends a request head. */
    static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int last4 = 0;
        int b;
        while ((b = in.read()) >= 0) {
            head.write(b);
            last4 = (last4 << 8) | b;
            if (last4 == 0x0d0a0d0a) {
                break;
            }
        }
        return head.toString(StandardCharsets.ISO_8859_1).strip().replace("\r\n", "\n");
    }

    @Override
    public void close() throws IOException {
        socket.close();
        acceptor.interrupt();
    }
}
