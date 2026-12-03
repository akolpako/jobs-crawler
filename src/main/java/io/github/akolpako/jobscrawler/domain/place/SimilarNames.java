package io.github.akolpako.jobscrawler.domain.place;

/**
 * Whether two names of places look like one: the same key, one starting with the other from four letters on, or
 * one or two letters apart (one up to five letters, two for longer names). It catches typos and a city made twice,
 * once under its region and once under its country; names in two languages ({@code Genf}, {@code Genève}) it does
 * not: the agent answers with the places it knows.
 */
final class SimilarNames {

    private static final int MIN_PREFIX = 4;
    private static final int SHORT_NAME = 5;

    private SimilarNames() {}

    static boolean similar(String key, String other) {
        if (key.equals(other)) {
            return true;
        }
        boolean keyShorter = key.length() <= other.length();
        String shorter = keyShorter ? key : other;
        String longer = keyShorter ? other : key;
        if (shorter.length() >= MIN_PREFIX && longer.startsWith(shorter)) {
            return true;
        }
        int allowed = longer.length() <= SHORT_NAME ? 1 : 2;
        return longer.length() - shorter.length() <= allowed && distance(key, other) <= allowed;
    }

    /** Levenshtein distance over UTF-16 units: keys are lower case and short. */
    private static int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int replace = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(replace, Math.min(previous[j], current[j - 1]) + 1);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }
}
