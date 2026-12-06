package io.github.akolpako.jobscrawler.adapter.out.cv;

/** Counts characters that stand for no letter, as glyphs without a Unicode mapping come out of a reader. */
final class Unmapped {

    private Unmapped() {}

    static int count(String text) {
        return (int) text.codePoints().filter(Unmapped::isUnmapped).count();
    }

    private static boolean isUnmapped(int codePoint) {
        if (codePoint == '\n' || codePoint == '\r' || codePoint == '\t') {
            return false;
        }
        int type = Character.getType(codePoint);
        return codePoint == 0xFFFD || type == Character.PRIVATE_USE || type == Character.CONTROL;
    }
}
