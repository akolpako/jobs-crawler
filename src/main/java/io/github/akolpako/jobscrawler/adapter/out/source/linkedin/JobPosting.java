package io.github.akolpako.jobscrawler.adapter.out.source.linkedin;

import io.github.akolpako.jobscrawler.adapter.out.source.HtmlText;
import io.github.akolpako.jobscrawler.domain.duplicate.PostingFacts;
import io.github.akolpako.jobscrawler.domain.shared.InvisibleChars;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jspecify.annotations.Nullable;

/**
 * The guest fragment of one posting, {@code jobs-guest/jobs/api/jobPosting/<number>}.
 *
 * @param numbers        posting numbers the fragment names, in the urn and in the link of its title
 * @param closed         the top card says the posting no longer accepts applications
 * @param applyButton    the top card offers to apply, on LinkedIn or on the employer's site
 * @param text           the description as plain text with the criteria (seniority, employment type…) as lines
 *                       after it; empty when the fragment has no description, for example a login wall or a
 *                       placeholder
 * @param employmentType the criterion {@code Employment type}, for example {@code Full-time}; {@code null} when the
 *                       fragment does not give it
 * @param logoUrl        the employer's logo in the top card; {@code null} when it shows none
 */
record JobPosting(
        Set<String> numbers,
        boolean closed,
        boolean applyButton,
        String text,
        @Nullable String employmentType,
        @Nullable String logoUrl) {

    private static final Pattern URN = Pattern.compile("jobPosting:(\\d+)");
    private static final Pattern TITLE_LINK = Pattern.compile("/jobs/view/(?:[^/?#]*-)?(\\d{7,})/?(?:[?#]|$)");
    private static final String APPLY = "[data-tracking-control-name^=public_jobs_apply-link],"
            + "[data-impression-id^=public_jobs_apply-link], #job-details-topcard-apply-modal";

    JobPosting {
        numbers = Set.copyOf(numbers);
    }

    static JobPosting parse(String html) {
        Document document = Jsoup.parse(html);
        Element topCard = document.selectFirst("section.top-card-layout");
        boolean closed = topCard != null && topCard.selectFirst(".closed-job__flavor") != null;
        boolean apply = topCard != null && topCard.selectFirst(APPLY) != null;
        List<Criterion> criteria = document.select(".description__job-criteria-item").stream()
                .map(JobPosting::criterion)
                .flatMap(Optional::stream)
                .toList();
        String employmentType = criteria.stream()
                .filter(criterion -> criterion.name().equalsIgnoreCase(PostingFacts.EMPLOYMENT_TYPE))
                .map(Criterion::value)
                .findFirst()
                .orElse(null);
        return new JobPosting(
                numbers(document, topCard),
                closed,
                apply,
                text(document, criteria),
                employmentType,
                CompanyLogo.in(topCard));
    }

    /** The facts of the criteria that have a field. */
    Attrs attrs() {
        return new Attrs(null, null, null, null, null, employmentType);
    }

    /** The fragment is of this posting and of no other. */
    boolean isOf(String number) {
        return numbers.equals(Set.of(number));
    }

    private static Set<String> numbers(Document document, @Nullable Element topCard) {
        Set<String> numbers = new HashSet<>();
        for (Element element : document.select("[data-semaphore-content-urn], [data-entity-urn], [data-item-urn]")) {
            element.attributes().forEach(attribute -> {
                Matcher urn = URN.matcher(attribute.getValue());
                while (urn.find()) {
                    numbers.add(urn.group(1));
                }
            });
        }
        Element title = topCard == null ? null : topCard.selectFirst("a.topcard__link[href]");
        if (title != null) {
            Matcher link = TITLE_LINK.matcher(title.attr("href"));
            if (link.find()) {
                numbers.add(link.group(1));
            }
        }
        return numbers;
    }

    private static String text(Document document, List<Criterion> criteria) {
        Element markup = document.selectFirst(".show-more-less-html__markup");
        String description = markup == null ? "" : HtmlText.toPlainText(markup.html());
        if (description.isEmpty() || criteria.isEmpty()) {
            return description;
        }
        return description + "\n"
                + String.join("\n", criteria.stream().map(Criterion::line).toList());
    }

    /** Empty when either half is missing. */
    private static Optional<Criterion> criterion(Element item) {
        Element name = item.selectFirst(".description__job-criteria-subheader");
        Element value = item.selectFirst(".description__job-criteria-text");
        if (name == null
                || value == null
                || name.text().isBlank()
                || value.text().isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new Criterion(
                InvisibleChars.remove(name.text().strip()),
                InvisibleChars.remove(value.text().strip())));
    }

    /** One criterion of the posting, {@code Seniority level} and {@code Mid-Senior level}. */
    private record Criterion(String name, String value) {

        /** {@code Seniority level: Mid-Senior level}. */
        String line() {
            return name + ": " + value;
        }
    }
}
