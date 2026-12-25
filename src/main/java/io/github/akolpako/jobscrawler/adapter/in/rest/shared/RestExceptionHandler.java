package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.MainLanguageQuery;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvAdviceRunningException;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvMissingException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationRunningException;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderInUseException;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderUnreachableException;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.InvalidPartException;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.tracker.UnknownApplicationException;
import io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.tracker.DuplicateApplicationException;
import io.github.akolpako.jobscrawler.domain.model.AiTaskName;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Localized;
import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Answers errors as RFC 9457 problem details, like Spring's own errors with {@code spring.mvc.problemdetails}. A
 * refusal of the domain or of a use case is the client's to fix and keeps its message, written in the main language;
 * any other exception is a fault of the server: 500 without its message, which goes to the log
 * with the stack, in English.
 */
@RestControllerAdvice
class RestExceptionHandler {

    static final String INTERNAL_ERROR = "Internal error, see the server log";

    private static final Logger log = LoggerFactory.getLogger(RestExceptionHandler.class);

    private final MainLanguageQuery language;

    RestExceptionHandler(MainLanguageQuery language) {
        this.language = language;
    }

    @ExceptionHandler(InvalidRequestException.class)
    ProblemDetail invalidRequest(InvalidRequestException e) {
        return problem(HttpStatus.BAD_REQUEST, e);
    }

    /** The type of the answer is set, because the header that failed to parse is the one an answer is negotiated by. */
    @ExceptionHandler(InvalidMediaTypesException.class)
    ResponseEntity<ProblemDetail> invalidMediaTypes(InvalidMediaTypesException e) {
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem(HttpStatus.BAD_REQUEST, e));
    }

    /** An archive to import that the server cannot read or that does not match its manifest. */
    @ExceptionHandler(InvalidArchiveException.class)
    ProblemDetail invalidArchive(InvalidArchiveException e) {
        return problem(HttpStatus.BAD_REQUEST, e);
    }

    @ExceptionHandler(UnknownSourceException.class)
    ProblemDetail unknownSource(UnknownSourceException e) {
        return problem(HttpStatus.BAD_REQUEST, e);
    }

    @ExceptionHandler(SourceWithoutAdapterException.class)
    ProblemDetail sourceWithoutAdapter(SourceWithoutAdapterException e) {
        return problem(HttpStatus.BAD_REQUEST, e);
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e);
    }

    @ExceptionHandler(CvMissingException.class)
    ProblemDetail cvMissing(CvMissingException e) {
        return problem(HttpStatus.NOT_FOUND, e);
    }

    @ExceptionHandler(UnknownApplicationException.class)
    ProblemDetail unknownApplication(UnknownApplicationException e) {
        return problem(HttpStatus.NOT_FOUND, e);
    }

    /** Another application already holds the link, or the company, role and day, the change gives this one. */
    @ExceptionHandler(DuplicateApplicationException.class)
    ProblemDetail duplicateApplication(DuplicateApplicationException e) {
        return problem(HttpStatus.CONFLICT, e);
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail conflict(ConflictException e) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, e);
        URI type = e.type();
        if (type != null) {
            problem.setType(type);
        }
        return problem;
    }

    /** The answer lists the runs still in progress, so the client can follow them. */
    @ExceptionHandler(CollectionInProgressException.class)
    ProblemDetail collectionInProgress(CollectionInProgressException e) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, e);
        problem.setProperty("runIds", e.runIds());
        return problem;
    }

    /** The answer lists the calls for the same target still going; none when only the lock is held. */
    @ExceptionHandler(CvAdviceRunningException.class)
    ProblemDetail cvAdviceRunning(CvAdviceRunningException e) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, e);
        problem.setProperty("runIds", e.runIds());
        return problem;
    }

    /** The answer lists the runs of the built-in evaluation still going; none when only an import holds its lock. */
    @ExceptionHandler(EvaluationRunningException.class)
    ProblemDetail evaluationRunning(EvaluationRunningException e) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, e);
        problem.setProperty("runIds", e.runIds());
        return problem;
    }

    /** The answer lists the tasks that would be left without a model. */
    @ExceptionHandler(ProviderInUseException.class)
    ProblemDetail providerInUse(ProviderInUseException e) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, e);
        problem.setProperty("tasks", e.tasks().stream().map(ApiKeys::of).toList());
        return problem;
    }

    /** The answer names the part, so the client leads the user back to its page. */
    @ExceptionHandler(InvalidPartException.class)
    ProblemDetail invalidPart(InvalidPartException e) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, e);
        problem.setProperty("part", e.part());
        return problem;
    }

    /** A write lost to another one after the retries: the client reads again and decides again. */
    @ExceptionHandler(ConcurrentUpdateException.class)
    ProblemDetail concurrentUpdate(ConcurrentUpdateException e) {
        return problem(HttpStatus.CONFLICT, e);
    }

    @ExceptionHandler(SettingsNotConfiguredException.class)
    ProblemDetail settingsNotConfigured(SettingsNotConfiguredException e) {
        return problem(HttpStatus.CONFLICT, e);
    }

    @ExceptionHandler(CriteriaNotConfiguredException.class)
    ProblemDetail criteriaNotConfigured(CriteriaNotConfiguredException e) {
        return problem(HttpStatus.CONFLICT, e);
    }

    @ExceptionHandler(ProviderUnreachableException.class)
    ProblemDetail providerUnreachable(ProviderUnreachableException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, e);
    }

    /** A refusal of one AI task names it by its key too, so the client shows the refusal at the task. */
    @ExceptionHandler(InvalidValueException.class)
    ProblemDetail invalidValue(InvalidValueException e) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, e);
        AiTaskName.in(e.message()).ifPresent(task -> problem.setProperty("task", ApiKeys.of(task)));
        return problem;
    }

    @ExceptionHandler(IllegalTransitionException.class)
    ProblemDetail illegalTransition(IllegalTransitionException e) {
        return problem(HttpStatus.CONFLICT, e);
    }

    /** Spring's own errors (bad JSON, unknown path) are answered before this by Spring's handler of problem details. */
    @ExceptionHandler(Exception.class)
    ProblemDetail fault(Exception e) {
        log.error("Request failed", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_ERROR);
    }

    private ProblemDetail problem(HttpStatus status, Localized e) {
        return ProblemDetail.forStatusAndDetail(status, e.message().in(language.mainLanguage()));
    }
}
