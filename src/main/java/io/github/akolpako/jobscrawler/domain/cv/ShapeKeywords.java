package io.github.akolpako.jobscrawler.domain.cv;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The technical names of a vacancy told by their shape, without a model: a word of capitals ({@code AWS}), a capital
 * inside a word ({@code PostgreSQL}), a digit or {@code . + #} inside a word ({@code Node.js}, {@code C#},
 * {@code K8s}). Company forms, places, abbreviations of prose and language levels have the same shape and are left
 * out by a stop list; words of a heading set in capitals are told by {@link CapitalsHeadings}.
 */
final class ShapeKeywords {

    static final int MAX = 40;

    static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}.+#]*");

    static final Set<String> STOP = Set.of(
            "ag", "gmbh", "sa", "sarl", "sàrl", "kg", "se", "inc", "ltd", "llc", "plc", "ch", "eu", "us", "usa", "uk",
            "de", "dach", "emea", "hr", "it", "cv", "ceo", "cfo", "coo", "cto", "chf", "eur", "usd", "fte", "kmu", "ok",
            "e.g", "i.e", "z.b", "u.a", "d.h", "bzw", "etc", "inkl", "evtl", "usw", "ca", "a1", "a2", "b1", "b2", "c1",
            "c2", "m", "w", "d", "f");

    private ShapeKeywords() {}

    static List<String> of(String text) {
        Set<String> abbreviations = CapitalsHeadings.abbreviations(text);
        Map<String, String> terms = new LinkedHashMap<>();
        Matcher tokens = TOKEN.matcher(text);
        while (tokens.find() && terms.size() < MAX) {
            String token = trimTrailingDots(tokens.group());
            String key = CvTerms.normalize(token);
            boolean technical = hasOtherShape(token) || allCapitals(token) && abbreviations.contains(key);
            if (technical && !STOP.contains(token.toLowerCase(Locale.ROOT))) {
                terms.putIfAbsent(key, token);
            }
        }
        return new ArrayList<>(terms.values());
    }

    /** A shape no heading gives a word. */
    private static boolean hasOtherShape(String token) {
        return token.chars().anyMatch(Character::isLetter) && (capitalInside(token) || markInside(token));
    }

    private static boolean allCapitals(String token) {
        long letters = token.chars().filter(Character::isLetter).count();
        return letters >= 2 && token.chars().filter(Character::isLetter).allMatch(Character::isUpperCase);
    }

    private static boolean capitalInside(String token) {
        for (int i = 1; i < token.length(); i++) {
            if (Character.isUpperCase(token.charAt(i)) && Character.isLowerCase(token.charAt(i - 1))) {
                return true;
            }
        }
        return false;
    }

    private static boolean markInside(String token) {
        for (int i = 1; i < token.length(); i++) {
            char c = token.charAt(i);
            if (Character.isDigit(c) || c == '.' || c == '+' || c == '#') {
                return true;
            }
        }
        return false;
    }

    static String trimTrailingDots(String token) {
        int end = token.length();
        while (end > 1 && token.charAt(end - 1) == '.') {
            end--;
        }
        return token.substring(0, end);
    }
}
