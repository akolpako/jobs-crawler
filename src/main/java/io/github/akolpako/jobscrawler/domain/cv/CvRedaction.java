package io.github.akolpako.jobscrawler.domain.cv;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text of the CV as the server sends it to a provider: e-mail addresses, phones and links replaced by marks, and
 * at most {@link #MAX_TEXT} characters. The checks without a model advise on contacts, so the model needs none. The
 * name, the address and the employers stay: they cannot be found reliably.
 */
public final class CvRedaction {

    public static final String EMAIL = "[email]";
    public static final String PHONE = "[phone]";
    public static final String LINK = "[link]";

    /** The most characters of a CV or a vacancy text sent to a provider, so that the worst price of a call is bound. */
    public static final int MAX_TEXT = 30_000;

    private static final Pattern EMAIL_ADDRESS = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern WEB_LINK = Pattern.compile("(?i)(https?://|www\\.|linkedin\\.com/)[^\\s<>\"]*");

    private CvRedaction() {}

    public static String redact(String text) {
        String marked = EMAIL_ADDRESS.matcher(text).replaceAll(EMAIL);
        marked = WEB_LINK.matcher(marked).replaceAll(LINK);
        return shortened(phonesMarked(marked));
    }

    /** At most {@link #MAX_TEXT} characters. */
    public static String shortened(String text) {
        return text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
    }

    private static String phonesMarked(String text) {
        Matcher candidates = CvContacts.PHONE_CANDIDATE.matcher(text);
        StringBuilder marked = new StringBuilder();
        while (candidates.find()) {
            String found = candidates.group();
            candidates.appendReplacement(marked, Matcher.quoteReplacement(CvContacts.isPhone(found) ? PHONE : found));
        }
        candidates.appendTail(marked);
        return marked.toString();
    }
}
