package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the UI on its own addresses. The UI routes in the browser, so opening or reloading {@code /vacancies} must
 * answer the UI's {@code index.html}, as {@code /} does.
 *
 * <p>Forwards a path whose first segment has no dot and is not {@code api}, {@code mcp} or {@code actuator}. Files
 * of the built UI ({@code main-….js}, {@code favicon.ico}) have a dot and stay with the static resources; an unknown
 * {@code /api} or {@code /actuator} path still answers 404. Without a built UI the forward answers 404 too.
 */
@Controller
class UiRoutesController {

    private static final String FIRST_SEGMENT = "{segment:(?!api$|mcp$|actuator$)[^.]+}";

    @GetMapping({"/" + FIRST_SEGMENT, "/" + FIRST_SEGMENT + "/**"})
    String index() {
        return "forward:/index.html";
    }
}
