package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaChangedException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.UnknownBatchException;
import io.github.akolpako.jobscrawler.application.port.in.model.RecordAgentCallUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownPlaceException;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownSpellingException;
import io.github.akolpako.jobscrawler.application.port.in.proposal.UnknownProposalException;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.tracker.UnknownApplicationException;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicatePlaceException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.tracker.DuplicateApplicationException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.shared.RefusedException;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns what a tool returns into its result: JSON written by the application's mapper, the same dates and numbers as
 * the REST API, without {@code null} fields. A refusal of the domain or of a use case becomes an error result with
 * its message for the agent to read and act on, in the main language; any other exception is a fault of the server:
 * an error result with a general text, the exception goes to the log with the stack. The server does not answer with
 * a protocol error. Every call, a refused one too, is noted as the last call of an agent.
 */
@Component
public class ToolResults {

    static final String INTERNAL_ERROR = "Internal error, see the server log";

    private static final Logger log = LoggerFactory.getLogger(ToolResults.class);

    private final JsonMapper json;
    private final MainLanguageQuery language;
    private final RecordAgentCallUseCase agentCalls;

    ToolResults(JsonMapper json, MainLanguageQuery language, RecordAgentCallUseCase agentCalls) {
        this.agentCalls = agentCalls;
        this.language = language;
        this.json = json.rebuild()
                .changeDefaultPropertyInclusion(inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_NULL))
                .build();
    }

    /** The language of the refusals, which a tool also holds the texts it takes to. */
    public MainLanguage mainLanguage() {
        return language.mainLanguage();
    }

    public CallToolResult call(String tool, Supplier<?> action) {
        agentCalls.agentCalled();
        try {
            Object result = action.get();
            String text = result instanceof String message ? message : json.writeValueAsString(result);
            return CallToolResult.builder().addTextContent(text).build();
        } catch (RefusedException
                | CollectionInProgressException
                | CriteriaChangedException
                | CvMissingException
                | CriteriaNotConfiguredException
                | SettingsNotConfiguredException
                | SourceWithoutAdapterException
                | UnknownBatchException
                | UnknownCompanyException
                | UnknownSourceException
                | UnknownVacancyException
                | UnknownPlaceException
                | UnknownSpellingException
                | UnknownProposalException
                | UnknownApplicationException
                | ConcurrentUpdateException
                | DuplicateApplicationException
                | DuplicateCompanyException
                | DuplicatePlaceException e) {
            log.info("Tool {} refused: {}", tool, e.toString());
            return error(e.message().in(language.mainLanguage()));
        } catch (RuntimeException e) {
            log.error("Tool {} failed", tool, e);
            return error(INTERNAL_ERROR);
        }
    }

    private static CallToolResult error(String text) {
        return CallToolResult.builder().isError(true).addTextContent(text).build();
    }
}
