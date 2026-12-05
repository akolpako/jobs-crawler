package io.github.akolpako.jobscrawler.application.port.out.company;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import org.jspecify.annotations.Nullable;

/**
 * A company's home page as read.
 *
 * @param address where the page came from after redirects: the root of the site to try when it declares no icon
 * @param icon    the absolute address of the square icon the page declares: an {@code apple-touch-icon}, an
 *                {@code icon} of 32 pixels or more, or else one without {@code sizes}, never an SVG; {@code null} when it declares none of them
 */
public record HomePage(String address, @Nullable String icon) {

    public HomePage {
        Texts.requireNonBlank(address, "address");
    }
}
