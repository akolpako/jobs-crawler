package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WebPropertiesTest {

    @ParameterizedTest
    @CsvSource({
        "http://jobs.home.lan:8731, http://jobs.home.lan:8731, jobs.home.lan",
        "http://Jobs.Home.lan:8731/, http://jobs.home.lan:8731, jobs.home.lan",
        "http://jobs.home.lan:80, http://jobs.home.lan, jobs.home.lan",
        "https://jobs.example.com:443, https://jobs.example.com, jobs.example.com",
        "https://jobs.example.com:80, https://jobs.example.com:80, jobs.example.com",
        "http://192.0.2.7:8731, http://192.0.2.7:8731, 192.0.2.7",
        "http://[2001:DB8::7]:8731, http://[2001:db8::7]:8731, [2001:db8::7]"
    })
    void allowedOrigins_address_isKeptAsBrowsersWriteItAndGivesItsHost(String entry, String origin, String host) {
        WebProperties properties = new WebProperties(List.of(entry));

        assertThat(properties.allowedOrigins()).containsExactly(origin);
        assertThat(properties.allowedHosts()).containsExactly(host);
    }

    @Test
    void allowedOrigins_blankEntries_areSkipped() {
        WebProperties properties = new WebProperties(List.of("", " "));

        assertThat(properties.allowedOrigins()).isEmpty();
        assertThat(properties.allowedHosts()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"jobs.home.lan", "jobs.home.lan:8731", "http://jobs.home.lan/app", "http://*.home.lan", "*"})
    void allowedOrigins_notAnAddress_isRefusedWithTheEntryAndAnExample(String entry) {
        List<String> entries = List.of(entry);

        assertThatThrownBy(() -> new WebProperties(entries))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("jobs.web.allowed-origins (JOBS_WEB_ALLOWED_ORIGINS) holds \"" + entry
                        + "\", not an address such as http://jobs.home.lan:8731");
    }
}
