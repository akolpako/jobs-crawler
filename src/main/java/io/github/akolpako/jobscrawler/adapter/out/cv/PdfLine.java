package io.github.akolpako.jobscrawler.adapter.out.cv;

/**
 * A run of text as the PDF draws it, on its page.
 *
 * @param page from 1
 * @param x    of its first letter, from the left edge
 * @param y    of its first letter, from the top edge
 */
record PdfLine(int page, String text, float x, float y, float pageWidth, float pageHeight) {}
