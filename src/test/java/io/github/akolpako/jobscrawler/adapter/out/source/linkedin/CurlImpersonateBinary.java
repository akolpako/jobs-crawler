package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * The real curl-impersonate binary for tests, as the image carries it. The first call downloads the pinned
 * release archive of this platform into {@code ~/.cache/jobs-crawler/curl-impersonate/<version>/}, checks its
 * SHA-256 and unpacks the binary into a temporary folder, then moves it in place atomically, so an
 * interrupted unpack leaves no partial binary; later calls reuse it. The version must equal {@code ARG
 * CURL_IMPERSONATE_VERSION} of the {@code Dockerfile}.
 */
public final class CurlImpersonateBinary {

    public static final String VERSION = "2.4.2";

    private static final List<Platform> PLATFORMS = List.of(
            new Platform(
                    "mac",
                    "aarch64",
                    "arm64-macos",
                    "9ee558d645486781105c97195bb261540339f40b2275fdb416b29718f537f6ee"),
            new Platform(
                    "linux",
                    "amd64",
                    "x86_64-linux-musl",
                    "aee33c289653a64201fe053545ad52cd3bbd94c7a93424fc08c6db569eb79f4f"),
            new Platform(
                    "linux",
                    "aarch64",
                    "aarch64-linux-musl",
                    "34e49caa81d0c52d2460c30436d54b3030664fa197e53daf5b16e12701e12a7a"));

    private CurlImpersonateBinary() {}

    /** The binary of this machine, downloaded on first use. */
    public static synchronized Path path() {
        Platform platform = platformOf(System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
        Path dir = Path.of(System.getProperty("user.home"), ".cache", "jobs-crawler", "curl-impersonate", VERSION);
        Path binary = dir.resolve(platform.archiveName()).resolve("curl-impersonate");
        if (Files.isExecutable(binary)) {
            return binary;
        }
        try {
            Files.createDirectories(binary.getParent());
            Path archive = download(platform, dir);
            Path unpacked = Files.createTempDirectory(dir, "unpack");
            unpack(archive, unpacked);
            Files.delete(archive);
            Files.move(unpacked.resolve("curl-impersonate"), binary, StandardCopyOption.ATOMIC_MOVE);
            Files.delete(unpacked);
            return binary;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot prepare curl-impersonate " + VERSION, e);
        }
    }

    /**
     * The archive for an {@code os.name} and {@code os.arch}.
     *
     * @throws IllegalStateException on a platform without a pinned archive: tests fail rather than skip
     */
    static Platform platformOf(String osName, String osArch) {
        String os = osName.toLowerCase(Locale.ROOT);
        String arch = "x86_64".equals(osArch) ? "amd64" : "arm64".equals(osArch) ? "aarch64" : osArch;
        return PLATFORMS.stream()
                .filter(platform ->
                        os.startsWith(platform.os()) && platform.arch().equals(arch))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No curl-impersonate " + VERSION + " archive for " + osName
                        + " " + osArch + "; supported: macOS arm64, Linux x86_64, Linux aarch64"));
    }

    private static Path download(Platform platform, Path dir) throws IOException {
        URI uri = URI.create("https://github.com/lexiforest/curl-impersonate/releases/download/v" + VERSION + "/"
                + platform.archiveName());
        Path partial = Files.createTempFile(dir, "download", ".tar.gz");
        try (HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build()) {
            HttpResponse<InputStream> response =
                    client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                throw new IOException(uri + " answered " + response.statusCode());
            }
            try (InputStream body = response.body()) {
                Files.copy(body, partial, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while downloading " + uri, e);
        }
        String actual = sha256(partial);
        if (!actual.equals(platform.sha256())) {
            Files.delete(partial);
            throw new IOException(
                    platform.archiveName() + " has SHA-256 " + actual + ", expected " + platform.sha256());
        }
        return partial;
    }

    private static void unpack(Path archive, Path target) throws IOException {
        Process tar = new ProcessBuilder("tar", "-xzf", archive.toString(), "-C", target.toString(), "curl-impersonate")
                .redirectErrorStream(true)
                .start();
        try {
            String output = new String(tar.getInputStream().readAllBytes());
            if (!tar.waitFor(60, TimeUnit.SECONDS) || tar.exitValue() != 0) {
                throw new IOException("tar failed on " + archive + ": " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while unpacking " + archive, e);
        }
    }

    private static String sha256(Path file) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A pinned release archive for one {@code os.name} prefix and normalized {@code os.arch}. */
    record Platform(String os, String arch, String suffix, String sha256) {

        String archiveName() {
            return "curl-impersonate-v" + VERSION + "." + suffix + ".tar.gz";
        }
    }
}
