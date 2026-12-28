package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.domain.company.Company.WebPage;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.List;
import java.util.Objects;

/** What the model answered on a brief: the brief and its findings, or none. */
public sealed interface BriefReply {

    /** Of every request the call took, searches included. */
    TokenUsage usage();

    /** @param brief a {@link BriefUpdate.Kind#SHORT} brief */
    record Written(BriefUpdate brief, TokenUsage usage) implements BriefReply {

        public Written {
            Objects.requireNonNull(brief, "brief");
            Objects.requireNonNull(usage, "usage");
        }
    }

    /**
     * A brief the server does not take as it is, but the model can correct without searching again.
     *
     * @param answer  the answer as the model gave it, opaque to the application
     * @param problem English: what is wrong and what to do about it
     * @param sources the web pages the search behind the answer used; a correction searches no more
     * @param searchSuggestions the HTML of that search, as in {@link BriefUpdate#searchSuggestions()}
     */
    record Refused(
            String answer, String problem, TokenUsage usage, List<WebPage> sources, List<String> searchSuggestions)
            implements BriefReply {

        public Refused {
            Objects.requireNonNull(answer, "answer");
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
            sources = List.copyOf(sources);
            searchSuggestions = List.copyOf(searchSuggestions);
        }

        public Refused(String answer, String problem, TokenUsage usage, List<WebPage> sources) {
            this(answer, problem, usage, sources, List.of());
        }

        public Refused(String answer, String problem, TokenUsage usage) {
            this(answer, problem, usage, List.of());
        }
    }

    /** @param problem English, why there is no brief: the model gave none, or not in the shape asked for */
    record NotWritten(String problem, TokenUsage usage) implements BriefReply {

        public NotWritten {
            Objects.requireNonNull(problem, "problem");
            Objects.requireNonNull(usage, "usage");
        }
    }
}
