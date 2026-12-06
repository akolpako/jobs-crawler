package io.github.akolpako.jobscrawler.domain.cv;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** Finds the periods of a CV ({@code 03/2019 – present}) and tells their formats and their order. */
final class CvDates {

    private static final Map<String, Integer> MONTHS = months();

    private static final String MONTH_NAME = MONTHS.keySet().stream()
            .sorted(Comparator.comparingInt(String::length).reversed())
            .map(Pattern::quote)
            .collect(Collectors.joining("|"));

    private static final String YEAR = "(?:19|20)\\d{2}";
    private static final String NUMBER = "(0?[1-9]|1[0-2])[/.](" + YEAR + ")";
    private static final String NAME = "(" + MONTH_NAME + ")\\.?\\s+(" + YEAR + ")";
    private static final String DATE = "(?:" + NUMBER + "|" + NAME + "|(" + YEAR + "))";
    private static final String NOW =
            "present|current|today|now|heute|bis heute|aktuell|jetzt|aujourd'hui|aujourd’hui|actuel|présent";

    /** Groups: 1–2 a numbered month and its year, 3–4 a named month and its year, 5 a year alone. */
    private static final Pattern RANGE = Pattern.compile(
            "(?<![\\p{L}\\d/.])" + DATE + "\\s*(?:[-–—]|to|bis|à)\\s*(?:" + DATE + "|" + NOW + ")(?![\\p{L}\\d])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final int END_GROUPS = 5;

    private CvDates() {}

    static CvFinding.Dates find(String text) {
        Set<CvDateFormat> formats = new LinkedHashSet<>();
        List<Start> starts = new ArrayList<>();
        Matcher range = RANGE.matcher(text);
        while (range.find()) {
            starts.add(start(range));
            addFormat(formats, range, 0);
            addFormat(formats, range, END_GROUPS);
        }
        return new CvFinding.Dates(List.copyOf(formats), starts.size(), descending(starts));
    }

    private static boolean descending(List<Start> starts) {
        for (int i = 1; i < starts.size(); i++) {
            if (starts.get(i).after(starts.get(i - 1))) {
                return false;
            }
        }
        return true;
    }

    private static Start start(Matcher range) {
        if (range.group(1) != null) {
            return new Start(Integer.parseInt(range.group(2)), Integer.parseInt(range.group(1)));
        }
        String name = range.group(3);
        if (name != null) {
            return new Start(Integer.parseInt(range.group(4)), MONTHS.get(name.toLowerCase(Locale.ROOT)));
        }
        return new Start(Integer.parseInt(range.group(END_GROUPS)), null);
    }

    private static void addFormat(Set<CvDateFormat> formats, Matcher range, int offset) {
        if (range.group(offset + 1) != null) {
            formats.add(CvDateFormat.MONTH_NUMBER);
        } else if (range.group(offset + 3) != null) {
            formats.add(CvDateFormat.MONTH_NAME);
        } else if (range.group(offset + END_GROUPS) != null) {
            formats.add(CvDateFormat.YEAR);
        }
    }

    /** @param month {@code null} for a year alone, which is compared by its year only */
    private record Start(int year, @Nullable Integer month) {

        boolean after(Start other) {
            if (year != other.year) {
                return year > other.year;
            }
            Integer mine = month;
            Integer theirs = other.month;
            return mine != null && theirs != null && mine > theirs;
        }
    }

    private static Map<String, Integer> months() {
        Map<String, Integer> months = new HashMap<>();
        List<List<String>> names = List.of(
                List.of("january", "jan", "januar", "janvier", "janv"),
                List.of("february", "feb", "februar", "février", "fevrier", "févr", "fev"),
                List.of("march", "mar", "märz", "maerz", "mrz", "mär", "mars"),
                List.of("april", "apr", "avril", "avr"),
                List.of("may", "mai"),
                List.of("june", "jun", "juni", "juin"),
                List.of("july", "jul", "juli", "juillet", "juil"),
                List.of("august", "aug", "août", "aout"),
                List.of("september", "sep", "sept", "septembre"),
                List.of("october", "oct", "oktober", "okt", "octobre"),
                List.of("november", "nov", "novembre"),
                List.of("december", "dec", "dezember", "dez", "décembre", "déc"));
        for (int month = 0; month < names.size(); month++) {
            for (String name : names.get(month)) {
                months.put(name, month + 1);
            }
        }
        return Map.copyOf(months);
    }
}
