package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CurlImpersonateBinaryTest {

    @Test
    void version_isTheOneOfTheDockerfile() throws IOException {
        String dockerfile = Files.readString(Path.of("Dockerfile"));

        assertThat(dockerfile).contains("ARG CURL_IMPERSONATE_VERSION=" + CurlImpersonateBinary.VERSION + "\n");
    }

    @Test
    void path_downloadsTheCheckedBinaryOfThisPlatform() throws IOException, InterruptedException {
        Path binary = CurlImpersonateBinary.path();

        Process version = new ProcessBuilder(binary.toString(), "--version").start();
        assertThat(version.waitFor()).isZero();
        assertThat(new String(version.getInputStream().readAllBytes(), StandardCharsets.UTF_8))
                .startsWith("curl 8.23.0-IMPERSONATE");
    }

    @ParameterizedTest
    @CsvSource({
        "Mac OS X, aarch64, arm64-macos",
        "Linux, amd64, x86_64-linux-musl",
        "Linux, x86_64, x86_64-linux-musl",
        "Linux, aarch64, aarch64-linux-musl"
    })
    void platformOf_supportedPlatform_givesItsArchive(String osName, String osArch, String suffix) {
        CurlImpersonateBinary.Platform platform = CurlImpersonateBinary.platformOf(osName, osArch);

        assertThat(platform.archiveName()).isEqualTo("curl-impersonate-v2.4.2." + suffix + ".tar.gz");
    }

    @Test
    void platformOf_unknownPlatform_failsWithTheSupportedOnes() {
        assertThatThrownBy(() -> CurlImpersonateBinary.platformOf("Windows 11", "amd64"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No curl-impersonate 2.4.2 archive for Windows 11 amd64;"
                        + " supported: macOS arm64, Linux x86_64, Linux aarch64");
    }
}
