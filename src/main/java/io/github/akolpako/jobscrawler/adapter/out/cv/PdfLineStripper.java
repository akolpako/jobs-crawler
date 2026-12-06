package io.github.akolpako.jobscrawler.adapter.out.cv;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Writes the text in the order of the content stream, as a simple parser gives it, and keeps where each run of it
 * starts for the heuristics of the layout. One stripper reads one file.
 */
final class PdfLineStripper extends PDFTextStripper {

    private final List<PdfLine> lines = new ArrayList<>();

    PdfLineStripper() {
        setSortByPosition(false);
    }

    List<PdfLine> lines() {
        return List.copyOf(lines);
    }

    @Override
    protected void writeString(String text, List<TextPosition> positions) throws IOException {
        super.writeString(text, positions);
        if (positions.isEmpty() || text.isBlank()) {
            return;
        }
        TextPosition first = positions.getFirst();
        PDRectangle box = getCurrentPage().getMediaBox();
        lines.add(new PdfLine(
                getCurrentPageNo(),
                text.strip(),
                first.getXDirAdj(),
                first.getYDirAdj(),
                box.getWidth(),
                box.getHeight()));
    }
}
