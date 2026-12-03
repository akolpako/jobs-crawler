package io.github.akolpako.jobscrawler.adapter.out.source;

import io.github.akolpako.jobscrawler.domain.shared.InvisibleChars;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;
import org.jspecify.annotations.Nullable;

/**
 * Turns a posting's HTML into the plain text that is stored and given to the model: one line per block, list items
 * prefixed with {@code "- "}, whitespace collapsed, no empty lines.
 *
 * <p>Only what a reader of the page sees gets in: elements hidden by the {@code hidden} attribute,
 * {@code aria-hidden="true"} or an inline style ({@code display:none}, {@code visibility:hidden}, {@code opacity:0},
 * {@code font-size:0}, {@code mso-hide:all}) are skipped with everything inside them, and
 * {@linkplain InvisibleChars invisible characters} are removed. Hiding through CSS classes is not detected: that would
 * need a renderer.
 */
public final class HtmlText {

    /** Not text of the posting: document head, code, media and the page footer, which repeats the address. */
    private static final String SKIPPED = "head, script, style, noscript, template, iframe, svg, img, footer";

    private static final Set<String> BLOCKS = Set.of(
            "address",
            "article",
            "aside",
            "blockquote",
            "br",
            "dd",
            "div",
            "dl",
            "dt",
            "figcaption",
            "figure",
            "h1",
            "h2",
            "h3",
            "h4",
            "h5",
            "h6",
            "header",
            "hr",
            "li",
            "main",
            "nav",
            "ol",
            "p",
            "pre",
            "section",
            "table",
            "td",
            "th",
            "tr",
            "ul");

    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Z}]+");

    private static final Pattern CSS_COMMENT = Pattern.compile("/\\*.*?(\\*/|$)", Pattern.DOTALL);

    private static final Pattern IMPORTANT = Pattern.compile("!\\s*important$");

    private static final Pattern ZERO = Pattern.compile("[+-]?(0+\\.?0*|\\.0+)([a-z]+|%)?");

    private HtmlText() {}

    /** Returns an empty string when the HTML has no text. */
    public static String toPlainText(String html) {
        Document document = Jsoup.parse(html);
        document.select(SKIPPED).remove();
        Element body = document.body();
        if (isHidden(body)) {
            return "";
        }
        body.getAllElements().stream()
                .filter(element -> element != body && isHidden(element))
                .forEach(Element::remove);
        Writer writer = new Writer();
        NodeTraversor.traverse(writer, body);
        return writer.text();
    }

    private static boolean isHidden(Element element) {
        return element.hasAttr("hidden")
                || element.attr("aria-hidden").strip().equalsIgnoreCase("true")
                || isHiddenByStyle(element.attr("style"));
    }

    /**
     * Reads the inline style as a browser does: comments, case and spaces ignored, the last declaration of a property
     * wins unless an earlier one is {@code !important}.
     */
    private static boolean isHiddenByStyle(String style) {
        if (style.isBlank()) {
            return false;
        }
        Map<String, String> values = new HashMap<>();
        Map<String, Boolean> important = new HashMap<>();
        for (String declaration : CSS_COMMENT.matcher(style).replaceAll("").split(";")) {
            int colon = declaration.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String property = declaration.substring(0, colon).strip().toLowerCase(Locale.ROOT);
            String value = declaration.substring(colon + 1).strip().toLowerCase(Locale.ROOT);
            boolean isImportant = IMPORTANT.matcher(value).find();
            if (isImportant) {
                value = IMPORTANT.matcher(value).replaceAll("").strip();
            }
            if (!isImportant && important.getOrDefault(property, false)) {
                continue;
            }
            values.put(property, value);
            important.put(property, isImportant);
        }
        return "none".equals(values.get("display"))
                || "hidden".equals(values.get("visibility"))
                || "collapse".equals(values.get("visibility"))
                || isZero(values.get("opacity"))
                || isZero(values.get("font-size"))
                || "all".equals(values.get("mso-hide"));
    }

    private static boolean isZero(@Nullable String value) {
        return value != null && ZERO.matcher(value).matches();
    }

    private static final class Writer implements NodeVisitor {

        private final StringBuilder out = new StringBuilder();
        private boolean lineStart = true;
        private boolean bulletPending;

        @Override
        public void head(Node node, int depth) {
            if (node instanceof TextNode textNode) {
                write(textNode.getWholeText());
            } else if (node instanceof Element element && BLOCKS.contains(element.normalName())) {
                endLine();
                if (element.nameIs("li")) {
                    bulletPending = true;
                }
            }
        }

        @Override
        public void tail(Node node, int depth) {
            if (node instanceof Element element && BLOCKS.contains(element.normalName())) {
                endLine();
                if (element.nameIs("li")) {
                    bulletPending = false;
                }
            }
        }

        private void write(String raw) {
            String text = WHITESPACE.matcher(InvisibleChars.remove(raw)).replaceAll(" ");
            if (lineStart || out.charAt(out.length() - 1) == ' ') {
                text = text.stripLeading();
            }
            if (text.isEmpty()) {
                return;
            }
            if (bulletPending) {
                out.append("- ");
                bulletPending = false;
            }
            out.append(text);
            lineStart = false;
        }

        private void endLine() {
            if (lineStart) {
                return;
            }
            while (out.charAt(out.length() - 1) == ' ') {
                out.setLength(out.length() - 1);
            }
            out.append('\n');
            lineStart = true;
        }

        String text() {
            return out.toString().strip();
        }
    }
}
