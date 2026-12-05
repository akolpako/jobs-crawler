package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The input of the tool {@code save_brief}, in the shape of the text and findings of {@code company_save_brief}. A
 * finding left out keeps what is stored, as with the agent; what fails is a {@link MalformedReplyException}.
 */
record BriefAnswer(@Nullable String text, @Nullable FindingsJson findings) {

    BriefUpdate toUpdate() {
        String brief = ReplyFields.nonBlank(text, "text");
        FindingsJson found = findings;
        try {
            if (found == null) {
                return new BriefUpdate(BriefUpdate.Kind.SHORT, brief, null, null, null);
            }
            List<RedFlagJson> flags = found.redFlags();
            RatingJson rating = found.rating();
            String style = found.interviewStyle();
            return new BriefUpdate(
                    BriefUpdate.Kind.SHORT,
                    brief,
                    flags == null
                            ? null
                            : flags.stream().map(RedFlagJson::toDomain).toList(),
                    rating == null ? null : rating.toDomain(),
                    style == null ? null : ReplyFields.parse(Company.InterviewStyle.class, style));
        } catch (InvalidValueException e) {
            throw new MalformedReplyException(String.valueOf(e.getMessage()));
        }
    }

    record FindingsJson(
            @Nullable List<RedFlagJson> redFlags,
            @Nullable RatingJson rating,
            @Nullable String interviewStyle) {}

    record RedFlagJson(
            @Nullable String fact,
            @Nullable String source,
            @Nullable String date) {

        Company.RedFlag toDomain() {
            String month = ReplyFields.nonBlank(date, "redFlags.date");
            try {
                return new Company.RedFlag(
                        ReplyFields.nonBlank(fact, "redFlags.fact"),
                        ReplyFields.nonBlank(source, "redFlags.source"),
                        YearMonth.parse(month.strip()));
            } catch (DateTimeParseException e) {
                throw new MalformedReplyException("The month of a red flag is not like 2026-03: " + month);
            }
        }
    }

    record RatingJson(
            @Nullable Double value,
            @Nullable Integer reviews,
            @Nullable String source) {

        Company.EmployerRating toDomain() {
            Double given = value;
            if (given == null) {
                throw new MalformedReplyException("The field rating.value is missing");
            }
            return new Company.EmployerRating(given, reviews, ReplyFields.nonBlank(source, "rating.source"));
        }
    }
}
