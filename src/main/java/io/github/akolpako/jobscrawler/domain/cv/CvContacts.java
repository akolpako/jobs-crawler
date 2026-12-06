package io.github.akolpako.jobscrawler.domain.cv;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the e-mail, phone and LinkedIn link of a CV in its body or only in its header and footer. */
final class CvContacts {

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern LINKEDIN = Pattern.compile("linkedin\\.com/", Pattern.CASE_INSENSITIVE);

    /**
     * A phone starts with {@code +}, {@code 0} or a bracket and has digits, spaces, dots and brackets only: a dash or a
     * slash would take in the periods of a CV ({@code 01/2019 - 03/2021}).
     */
    private static final Pattern PHONE_CANDIDATE = Pattern.compile("(?<![\\w+.])[+0(][\\d .()]{6,}\\d");

    private static final Pattern MONTH_YEAR = Pattern.compile("\\b(0[1-9]|1[0-2])\\.(19|20)\\d{2}\\b");
    private static final int MIN_DIGITS = 8;
    private static final int MAX_DIGITS = 15;

    private CvContacts() {}

    static CvFinding.Contacts find(CvExtract extract) {
        String margins = extract.header() + "\n" + extract.footer();
        String body = withoutMargins(extract.text(), margins);
        return new CvFinding.Contacts(
                place(body, margins, CvContacts::hasEmail),
                place(body, margins, CvContacts::hasPhone),
                place(body, margins, CvContacts::hasLinkedIn));
    }

    static boolean hasPhone(String text) {
        Matcher candidates = PHONE_CANDIDATE.matcher(text);
        while (candidates.find()) {
            if (isPhone(candidates.group())) {
                return true;
            }
        }
        return false;
    }

    static boolean hasEmail(String text) {
        return EMAIL.matcher(text).find();
    }

    static boolean hasLinkedIn(String text) {
        return LINKEDIN.matcher(text.toLowerCase(Locale.ROOT)).find();
    }

    private static boolean isPhone(String candidate) {
        if (MONTH_YEAR.matcher(candidate).find()) {
            return false;
        }
        long digits = candidate.chars().filter(Character::isDigit).count();
        return digits >= MIN_DIGITS && digits <= MAX_DIGITS;
    }

    private static ContactPlace place(String body, String margins, Detector detector) {
        if (detector.in(body)) {
            return ContactPlace.BODY;
        }
        return detector.in(margins) ? ContactPlace.HEADER_ONLY : ContactPlace.MISSING;
    }

    /** A PDF's header lines stand in its text as well; only what is left counts as the body. */
    private static String withoutMargins(String text, String margins) {
        String body = text;
        for (String line : margins.split("\n")) {
            String repeated = line.strip();
            if (!repeated.isEmpty()) {
                body = body.replace(repeated, " ");
            }
        }
        return body;
    }

    @FunctionalInterface
    private interface Detector {
        boolean in(String text);
    }
}
