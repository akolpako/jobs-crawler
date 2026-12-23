package io.github.akolpako.jobscrawler.adapter.out.source;

import io.github.akolpako.jobscrawler.application.port.out.place.TownFileSource;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Locale;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/**
 * The file of a country's towns from the GeoNames dump ({@code https://download.geonames.org/export/dump/CH.zip}).
 * The address is {@code jobs.places.towns} with {@code {country}} in it; tests point it to files of their own, so
 * that no test downloads anything.
 */
@Component
@EnableConfigurationProperties(TownFileProperties.class)
class GeoNamesTownFiles implements TownFileSource {

    private static final Duration CONNECT = Duration.ofSeconds(10);
    private static final Duration ANSWER = Duration.ofMinutes(5);

    private final TownFileProperties properties;
    private final ResourceLoader resources;
    private final HttpClient http;

    GeoNamesTownFiles(TownFileProperties properties, ResourceLoader resources) {
        this.properties = properties;
        this.resources = resources;
        this.http = HttpClient.newBuilder()
                .connectTimeout(CONNECT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public InputStream open(String country) throws IOException {
        String location = properties.towns().replace("{country}", country.toUpperCase(Locale.ROOT));
        if (!location.startsWith("http")) {
            Resource file = resources.getResource(location);
            if (!file.exists()) {
                throw new FileNotFoundException("there is no file " + location);
            }
            return file.getInputStream();
        }
        return downloaded(URI.create(location));
    }

    /** The whole file, so that a broken download is known before any stored town is replaced by it. */
    private InputStream downloaded(URI uri) throws IOException {
        Path file = Files.createTempFile("towns-", ".zip");
        try {
            HttpResponse<Path> response = send(uri, file);
            if (response.statusCode() != 200) {
                throw new IOException(uri.getHost() + " answered " + response.statusCode());
            }
            return Files.newInputStream(file, StandardOpenOption.DELETE_ON_CLOSE);
        } catch (IOException e) {
            Files.deleteIfExists(file);
            throw e;
        }
    }

    private HttpResponse<Path> send(URI uri, Path file) throws IOException {
        try {
            return http.send(
                    HttpRequest.newBuilder(uri).timeout(ANSWER).GET().build(), HttpResponse.BodyHandlers.ofFile(file));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("the download from " + uri.getHost() + " was interrupted", e);
        } catch (IOException e) {
            throw new IOException(
                    uri.getHost() + " did not answer (" + e.getClass().getSimpleName() + ")", e);
        }
    }
}
