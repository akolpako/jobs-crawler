package io.github.akolpako.jobscrawler.adapter.in.mcp.tracker;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.FileInput;
import io.github.akolpako.jobscrawler.application.port.in.shared.PipelineCalendar;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationRegistration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TimelineEntry;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TrackApplicationsUseCase;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * The user's applications, for the summary of {@code /jobs status}, for those sent outside the pipeline and for what
 * happened after sending. A blank string the agent sends counts as left out, so a stray empty value never erases a
 * stored one: erasing the channel or the salary is a change in the UI.
 */
@Component
public class ApplicationTools {

    private final TrackApplicationsUseCase applications;
    private final ToolResults results;
    private final PipelineCalendar calendar;

    ApplicationTools(TrackApplicationsUseCase applications, ToolResults results, PipelineCalendar calendar) {
        this.applications = applications;
        this.results = results;
        this.calendar = calendar;
    }

    @McpTool(
            name = "applications_list",
            description = """
            The user's applications, newest first: company, role, link, the date sent, the vacancy when it came \
            through the pipeline, the status (applied, interview, offer, rejected, withdrawn, no_response), the \
            timeline of events after sending, the channel, the salary asked and the paths of the note and the \
            files sent. An applied or interview application also has quietDays, the days since its last event or \
            since sending, and a reminder after 14 quiet days: follow_up when no note starting "Follow-up sent" was \
            recorded, no_answer when such a note is the last event; both are left out when they do not apply.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = true,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult list() {
        return results.call("applications_list", () -> {
            LocalDate today = calendar.today();
            return applications.list().stream()
                    .map(application -> ApplicationView.from(application, today))
                    .toList();
        });
    }

    // The parameters are the tool's input schema the agent sees; a record would nest them under one object.
    @SuppressWarnings("PMD.ExcessiveParameterList")
    @McpTool(
            name = "application_register",
            description = """
            Records an application the user sent outside the pipeline. A vacancy of the pipeline marked applied \
            records its own: do not register it again. The application is linked to the stored company its name \
            or an alias matches; new vacancies of that company then get the already_applied flag. Calling it again \
            is safe: when an application with the same link, or the same company and role sent on the same day, is \
            stored already, that one is returned unchanged with alreadyRegistered true, and the channel, salary and \
            paths given are not written; change it with application_update.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult register(
            @McpToolParam(description = "The company's name") String company,
            @McpToolParam(description = "The role applied for") String role,
            @McpToolParam(description = "Address of the posting", required = false) @Nullable String link,
            @McpToolParam(description = "ISO date the application was sent; default today", required = false) @Nullable
                    String appliedAt,
            @McpToolParam(
                            description =
                                    "How it was sent, as the user said: LinkedIn, the company's site, a " + "recruiter",
                            required = false)
                    @Nullable
                    String channel,
            @McpToolParam(description = "The salary asked for, as the user said", required = false) @Nullable
                    String salary,
            @McpToolParam(description = "Full path of the application note", required = false) @Nullable
                    String notePath,
            @McpToolParam(description = "The files sent", required = false) @Nullable List<FileInput> files) {
        return results.call(
                "application_register",
                () -> RegistrationView.from(
                        applications.register(new ApplicationRegistration(
                                company,
                                role,
                                blankToNull(link),
                                date(appliedAt, "appliedAt"),
                                blankToNull(channel),
                                blankToNull(salary),
                                blankToNull(notePath),
                                files(files))),
                        calendar.today()));
    }

    // The parameters are the tool's input schema the agent sees; a record would nest them under one object.
    @SuppressWarnings("PMD.ExcessiveParameterList")
    @McpTool(
            name = "application_update",
            description = """
            Changes an application from applications_list (its id) and records what happened after sending. \
            Record an event only from the user's words: status, note and at make one event. status is one of \
            interview, offer, rejected, withdrawn, no_response; an event that does not change the status needs a \
            note. at is the ISO day of the event, default today. appliedAt, channel and salary replace the stored \
            ones. notePath and files replace the stored paths, and for an application of the pipeline the paths of \
            its vacancy's preparation too. Left out or blank keeps the stored value: the channel and the salary \
            are erased in the UI, not here. Each call adds its event, so after an error repeat it without the \
            event when the event was recorded. Returns the application.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = false,
                            openWorldHint = false))
    CallToolResult update(
            @McpToolParam(description = "The application id from applications_list") String id,
            @McpToolParam(
                            description = "The status the event sets: interview, offer, rejected, withdrawn or "
                                    + "no_response",
                            required = false)
                    @Nullable
                    String status,
            @McpToolParam(description = "What happened, in the user's words", required = false) @Nullable String note,
            @McpToolParam(description = "ISO day of the event; default today", required = false) @Nullable String at,
            @McpToolParam(description = "ISO date the application was sent", required = false) @Nullable
                    String appliedAt,
            @McpToolParam(description = "How it was sent", required = false) @Nullable String channel,
            @McpToolParam(description = "The salary asked for", required = false) @Nullable String salary,
            @McpToolParam(description = "Full path of the application note", required = false) @Nullable
                    String notePath,
            @McpToolParam(description = "The files sent; replaces the stored list, empty keeps it", required = false)
                    @Nullable
                    List<FileInput> files) {
        return results.call("application_update", () -> {
            ApplicationUpdate update = new ApplicationUpdate(
                    event(status, note, at),
                    date(appliedAt, "appliedAt"),
                    blankToNull(channel),
                    blankToNull(salary),
                    blankToNull(notePath),
                    files(files));
            return ApplicationView.from(applications.update(id, update, null), calendar.today());
        });
    }

    private static @Nullable TimelineEntry event(@Nullable String status, @Nullable String note, @Nullable String at) {
        String key = blankToNull(status);
        String text = blankToNull(note);
        LocalDate day = date(at, "at");
        if (key == null && text == null && day == null) {
            return null;
        }
        return new TimelineEntry(day, key == null ? null : ApplicationStatus.ofEvent(key), text);
    }

    private static List<FileRef> files(@Nullable List<FileInput> files) {
        return files == null
                ? List.of()
                : files.stream().map(FileInput::toDomain).toList();
    }

    private static @Nullable LocalDate date(@Nullable String value, String parameter) {
        String given = blankToNull(value);
        if (given == null) {
            return null;
        }
        try {
            return LocalDate.parse(given);
        } catch (DateTimeParseException e) {
            throw new InvalidValueException(McpRefusal.ISO_DATE.with(parameter, "2026-11-15"));
        }
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
