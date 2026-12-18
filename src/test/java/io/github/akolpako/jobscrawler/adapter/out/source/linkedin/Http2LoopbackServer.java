package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import org.apache.hc.core5.http.HttpException;
import org.apache.hc.core5.http2.hpack.HPackDecoder;
import org.apache.hc.core5.http2.hpack.HPackEncoder;
import org.apache.hc.core5.util.ByteArrayBuffer;

/**
 * A loopback server that speaks just enough HTTP/2 over TLS to answer one request per connection. It parses the
 * frames itself because a server API hides what matters here: it joins the {@code cookie} fields, loses the order of
 * the fields or does not tell the priority of the stream.
 */
final class Http2LoopbackServer implements AutoCloseable {

    private static final int PREFACE_LENGTH = 24;
    private static final int HPACK_TABLE = 4096;
    private static final int MAX_FRAME = 16_384;

    private static final int DATA = 0;
    private static final int HEADERS = 1;
    private static final int SETTINGS = 4;
    private static final int CONTINUATION = 9;

    private static final int END_STREAM = 0x1;
    private static final int ACK = 0x1;
    private static final int END_HEADERS = 0x4;
    private static final int PADDED = 0x8;
    private static final int PRIORITY = 0x20;

    private final SSLServerSocket socket;
    private final Function<String, byte[]> pages;
    private final List<String> setCookies;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private final Thread acceptor;

    /**
     * @param pages the body of the answer to a {@code :path}
     * @param setCookies the {@code Set-Cookie} values of every answer
     */
    Http2LoopbackServer(SSLContext context, Function<String, byte[]> pages, List<String> setCookies)
            throws IOException {
        this.socket = (SSLServerSocket)
                context.getServerSocketFactory().createServerSocket(0, 50, InetAddress.getLoopbackAddress());
        this.pages = pages;
        this.setCookies = List.copyOf(setCookies);
        this.acceptor = Thread.ofVirtual().start(this::acceptAll);
    }

    /** One request: its fields as {@code name: value} in the order on the wire, pseudo-headers included. */
    record Request(List<String> fields, StreamPriority priority) {}

    /** The priority in the {@code HEADERS} frame; the weight is 1 to 256, as RFC 7540 counts it. */
    record StreamPriority(int dependsOn, boolean exclusive, int weight) {}

    URI uri() {
        return URI.create("https://127.0.0.1:" + socket.getLocalPort());
    }

    List<Request> requests() {
        return List.copyOf(requests);
    }

    private void acceptAll() {
        while (!socket.isClosed()) {
            try (SSLSocket client = (SSLSocket) socket.accept()) {
                answer(client);
            } catch (IOException e) {
                if (!socket.isClosed()) {
                    throw new UncheckedIOException(e);
                }
            }
        }
    }

    private void answer(SSLSocket client) throws IOException {
        client.setHandshakeApplicationProtocolSelector((tls, offered) -> "h2");
        client.startHandshake();
        DataInputStream in = new DataInputStream(client.getInputStream());
        DataOutputStream out = new DataOutputStream(client.getOutputStream());
        in.readNBytes(PREFACE_LENGTH);
        write(out, SETTINGS, 0, 0, new byte[0]);
        write(out, SETTINGS, ACK, 0, new byte[0]);

        Frame headers = firstHeaders(in);
        Request request = request(headers, in);
        requests.add(request);

        write(out, HEADERS, END_HEADERS, headers.stream(), answerHead());
        writeBody(out, headers.stream(), pages.apply(path(request)));
        out.flush();
        client.getInputStream().transferTo(ByteArrayOutputStream.nullOutputStream());
    }

    private static Frame firstHeaders(DataInputStream in) throws IOException {
        Frame frame = Frame.read(in);
        while (frame.type() != HEADERS) {
            frame = Frame.read(in);
        }
        return frame;
    }

    private static Request request(Frame headers, DataInputStream in) throws IOException {
        ByteBuffer payload = ByteBuffer.wrap(headers.payload());
        int padding = headers.has(PADDED) ? Byte.toUnsignedInt(payload.get()) : 0;
        if (!headers.has(PRIORITY)) {
            throw new IOException("HEADERS without a priority");
        }
        int dependency = payload.getInt();
        StreamPriority priority = new StreamPriority(
                dependency & Integer.MAX_VALUE, dependency < 0, Byte.toUnsignedInt(payload.get()) + 1);
        ByteArrayOutputStream block = new ByteArrayOutputStream();
        block.write(payload.array(), payload.position(), payload.remaining() - padding);
        Frame last = headers;
        while (!last.has(END_HEADERS)) {
            last = Frame.read(in);
            if (last.type() != CONTINUATION) {
                throw new IOException("Frame of type " + last.type() + " inside a header block");
            }
            block.write(last.payload());
        }
        return new Request(fields(block.toByteArray()), priority);
    }

    private static List<String> fields(byte[] block) throws IOException {
        try {
            return new HPackDecoder(HPACK_TABLE, StandardCharsets.ISO_8859_1)
                    .decodeHeaders(ByteBuffer.wrap(block)).stream()
                            .map(field -> field.getName() + ": " + field.getValue())
                            .toList();
        } catch (HttpException e) {
            throw new IOException("Header block not decoded", e);
        }
    }

    private static String path(Request request) {
        return request.fields().stream()
                .filter(field -> field.startsWith(":path: "))
                .map(field -> field.substring(":path: ".length()))
                .findFirst()
                .orElseThrow();
    }

    private byte[] answerHead() throws IOException {
        HPackEncoder encoder = new HPackEncoder(HPACK_TABLE, StandardCharsets.ISO_8859_1);
        ByteArrayBuffer block = new ByteArrayBuffer(256);
        encoder.encodeHeader(block, ":status", "200", false);
        encoder.encodeHeader(block, "content-type", "text/html; charset=utf-8", false);
        for (String setCookie : setCookies) {
            encoder.encodeHeader(block, "set-cookie", setCookie, false);
        }
        return block.toByteArray();
    }

    private static void writeBody(DataOutputStream out, int stream, byte[] body) throws IOException {
        for (int sent = 0; sent < body.length; sent += MAX_FRAME) {
            int length = Math.min(MAX_FRAME, body.length - sent);
            byte[] part = new byte[length];
            System.arraycopy(body, sent, part, 0, length);
            write(out, DATA, sent + length == body.length ? END_STREAM : 0, stream, part);
        }
    }

    private static void write(DataOutputStream out, int type, int flags, int stream, byte[] payload)
            throws IOException {
        out.writeInt(payload.length << 8 | type);
        out.writeByte(flags);
        out.writeInt(stream);
        out.write(payload);
    }

    @Override
    public void close() throws IOException {
        socket.close();
        acceptor.interrupt();
    }

    private record Frame(int type, int flags, int stream, byte[] payload) {

        static Frame read(DataInputStream in) throws IOException {
            int lengthAndType = in.readInt();
            int flags = in.readUnsignedByte();
            int stream = in.readInt() & Integer.MAX_VALUE;
            byte[] payload = new byte[lengthAndType >>> 8];
            in.readFully(payload);
            return new Frame(lengthAndType & 0xFF, flags, stream, payload);
        }

        boolean has(int flag) {
            return (flags & flag) != 0;
        }
    }
}
