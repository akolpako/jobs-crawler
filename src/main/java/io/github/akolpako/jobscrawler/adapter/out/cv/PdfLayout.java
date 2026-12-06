package io.github.akolpako.jobscrawler.adapter.out.cv;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Heuristics of the layout of a PDF, from where its runs of text start. */
final class PdfLayout {

    /** The share of the width right of which a line starts a second column. */
    private static final float RIGHT_PART = 0.4f;

    /** The share of the lines of a page in the right part, beside a line of the left part, that makes two columns. */
    private static final float COLUMN_SHARE = 0.3f;

    /** Lines whose tops differ less than this, in points, share a height. */
    private static final float SAME_HEIGHT = 3f;

    /** The share of the height at the top and at the bottom where headers and footers lie. */
    private static final float EDGE = 0.08f;

    private final List<PdfLine> lines;

    PdfLayout(List<PdfLine> lines) {
        this.lines = List.copyOf(lines);
    }

    /** 2 when a page sets its text in two columns, 1 otherwise. */
    int columns() {
        Map<Integer, List<PdfLine>> pages = lines.stream().collect(Collectors.groupingBy(PdfLine::page));
        return pages.values().stream().anyMatch(PdfLayout::hasTwoColumns) ? 2 : 1;
    }

    /** The text at the top of the page that two pages or more repeat. */
    String header() {
        return repeated(line -> line.y() < line.pageHeight() * EDGE);
    }

    /** The text at the bottom of the page that two pages or more repeat. */
    String footer() {
        return repeated(line -> line.y() > line.pageHeight() * (1 - EDGE));
    }

    private static boolean hasTwoColumns(List<PdfLine> page) {
        List<PdfLine> left = page.stream().filter(line -> !isRight(line)).toList();
        long besideLeft = page.stream()
                .filter(PdfLayout::isRight)
                .filter(right -> left.stream().anyMatch(line -> Math.abs(line.y() - right.y()) < SAME_HEIGHT))
                .count();
        return besideLeft > 0 && besideLeft >= page.size() * COLUMN_SHARE;
    }

    private static boolean isRight(PdfLine line) {
        return line.x() > line.pageWidth() * RIGHT_PART;
    }

    private String repeated(Predicate<PdfLine> atEdge) {
        Map<String, Set<Integer>> pagesOfText = new LinkedHashMap<>();
        lines.stream()
                .filter(atEdge)
                .forEach(line -> pagesOfText
                        .computeIfAbsent(line.text(), text -> new LinkedHashSet<>())
                        .add(line.page()));
        return pagesOfText.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .map(Map.Entry::getKey)
                .collect(Collectors.joining("\n"));
    }
}
