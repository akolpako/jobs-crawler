package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.adapter.out.source.BrowserUserAgent;
import org.junit.jupiter.api.Test;

class CurlImpersonatePropertiesTest {

    @Test
    void new_nothingSet_takesTheImageBinaryChromeAndTheBuildCertificates() {
        CurlImpersonateProperties properties = new CurlImpersonateProperties(null, " ", "");

        assertThat(properties)
                .isEqualTo(new CurlImpersonateProperties("/usr/local/bin/curl-impersonate", "chrome154", null));
    }

    @Test
    void defaultTarget_browserUserAgent_nameTheSameChromeVersion() {
        assertThat(CurlImpersonateProperties.DEFAULT_TARGET)
                .matches("chrome" + BrowserUserAgent.VERSION + "(_[a-z]+)?");
    }
}
