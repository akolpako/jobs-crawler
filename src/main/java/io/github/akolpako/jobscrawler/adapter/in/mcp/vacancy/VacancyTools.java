package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpViews;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolResults;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.Decision;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.PreparationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.TranslateUseCase;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/** Passing on the user's decisions on vacancies from the chat, and what the agent saves to a vacancy. */
@Component
public class VacancyTools {

    private final DecideUseCase decide;
    private final TranslateUseCase translate;
    private final ToolResults results;

    VacancyTools(DecideUseCase decide, TranslateUseCase translate, ToolResults results) {
        this.decide = decide;
        this.translate = translate;
        this.results = results;
    }

    @McpTool(
            name = "vacancy_set_status",
            description = """
            Passes on the user's decision on a vacancy, only when the user said it: shortlisted (the user wants to \
            apply to a new one), rejected with a reason (from new, shortlisted, preparing or prepared), applied \
            (the user sent the application; records it with today's date and the files of the preparation), new \
            (the user takes back a decision: a shortlisted one, or one rejected before its application was prepared, \
            waits in Review again) or fetched (returns a filtered one to the hard rules). Returns the vacancy's new \
            status.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = true,
                            idempotentHint = false,
                            openWorldHint = false))
    CallToolResult setStatus(
            @McpToolParam(description = "The vacancy id") String id,
            @McpToolParam(description = "shortlisted, rejected, applied, new or fetched") String status,
            @McpToolParam(description = """
                    Why the user turns it down, as the key of a reject reason (rejectReasons of review_get: a hard \
                    rule key, minus_<n> for a minus of the criteria, or other); required for rejected. An unknown \
                    key fails with the list of keys. When none fits, use other and record the user's words with \
                    vacancy_add_decision.""", required = false) @Nullable String reason) {
        return results.call("vacancy_set_status", () -> {
            Decision decision = switch (McpKeys.parse(VacancyStatus.class, status, "status")) {
                case SHORTLISTED -> new Decision.Shortlist();
                case REJECTED -> {
                    if (reason == null || reason.isBlank()) {
                        throw new InvalidValueException(McpRefusal.REJECTION_NEEDS_REASON.with());
                    }
                    yield new Decision.Reject(reason.strip());
                }
                case APPLIED -> new Decision.Applied();
                case NEW -> new Decision.BackToReview();
                case FETCHED -> new Decision.ReturnToQueue();
                default -> throw new InvalidValueException(McpRefusal.STATUS.with());
            };
            Vacancy decided = decide.decide(id, decision, Actor.AGENT);
            return new StatusView(
                    McpViews.idOf(decided),
                    McpKeys.of(decided.status()),
                    decided.rejection().map(VacancyState.Rejected::reason).orElse(null),
                    decided.rejection().map(VacancyState.Rejected::label).orElse(null));
        });
    }

    @McpTool(
            name = "vacancy_set_preparation",
            description = """
            Records the preparation of an application by /jobs prepare. Call it with preparing when the \
            preparation of a shortlisted vacancy starts, and again with preparing whenever a file is made; call it \
            with prepared when the application is ready to send. Paths are full paths on the user's computer; the \
            server stores them as given and never opens them. A note path left out keeps the stored one; files \
            given replace the stored list, files left out or empty keep it. cvCheck: the last check of the CV \
            file, after the PDF is built. Send no score: the server keeps none. Replaces the stored check; left out \
            keeps it; a check whose file leaves the cv files is dropped. The user marks the vacancy applied. \
            Returns the vacancy's status and preparation.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult setPreparation(
            @McpToolParam(description = "The vacancy id") String id,
            @McpToolParam(description = "preparing or prepared") String status,
            @McpToolParam(description = "Full path of the application note", required = false) @Nullable
                    String notePath,
            @McpToolParam(
                            description = "Every file made so far; replaces the stored list, empty keeps it",
                            required = false)
                    @Nullable
                    List<FileInput> files,
            @McpToolParam(description = "The last check of the CV file, without a score", required = false) @Nullable
                    CvCheckInput cvCheck) {
        return results.call("vacancy_set_preparation", () -> {
            List<FileInput> given = files;
            CvCheckInput check = cvCheck;
            PreparationUpdate update = new PreparationUpdate(
                    McpKeys.parse(VacancyStatus.class, status, "status"),
                    blankToNull(notePath),
                    given == null
                            ? List.of()
                            : given.stream().map(FileInput::toDomain).toList(),
                    check == null ? null : check.toDomain());
            Vacancy prepared = decide.prepare(id, update, Actor.AGENT);
            return new PreparationStatusView(
                    McpViews.idOf(prepared),
                    McpKeys.of(prepared.status()),
                    PreparationView.from(prepared.preparation().orElse(null)));
        });
    }

    @McpTool(
            name = "vacancy_save_translation",
            description = """
            Saves the translation of a vacancy's text into targetLanguage, the language of the batch or of \
            vacancies_search, one call per vacancy, for a vacancy that passed the hard rules (rated or waiting for \
            the rating; not rejected by the rating). Translate the whole \
            text, do not summarise: keep every paragraph, one per line, and every list item as a line starting \
            with "- ", as in the original; translate, do not add or explain. A translation much shorter than the \
            text is refused. For a text already in that language, call it with sourceLanguage equal to \
            targetLanguage and no text: the vacancy is then not listed as untranslated again. The original text does not change and quotes are always checked \
            against it. A later call replaces the translation. Returns the vacancy id and the saved languages.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = true,
                            openWorldHint = false))
    CallToolResult saveTranslation(
            @McpToolParam(description = "The vacancy id") String id,
            @McpToolParam(description = "The language of the original text, ISO 639-1: de, fr, it, en")
                    String sourceLanguage,
            @McpToolParam(description = "The language of the translation: en, ru or de, the language of the batch")
                    String targetLanguage,
            @McpToolParam(
                            description = "The whole text in targetLanguage; leave out when sourceLanguage equals "
                                    + "targetLanguage",
                            required = false)
                    @Nullable
                    String text) {
        return results.call("vacancy_save_translation", () -> {
            Vacancy translated = translate.translate(id, sourceLanguage, targetLanguage, text);
            Translation saved = Objects.requireNonNull(translated.translation(), "translation saved");
            String savedText = saved.text();
            return new TranslationSavedView(
                    McpViews.idOf(translated),
                    saved.sourceLanguage(),
                    saved.targetLanguage().key(),
                    savedText == null ? 0 : savedText.length());
        });
    }

    @McpTool(
            name = "vacancy_add_decision",
            description = """
            Adds the user's note to a vacancy, in any status: why it was taken or turned down, what to ask at the \
            interview. Returns all notes of the vacancy.""",
            annotations =
                    @McpAnnotations(
                            readOnlyHint = false,
                            destructiveHint = false,
                            idempotentHint = false,
                            openWorldHint = false))
    CallToolResult addDecision(
            @McpToolParam(description = "The vacancy id") String id,
            @McpToolParam(description = "The note, in the user's words") String text) {
        return results.call("vacancy_add_decision", () -> {
            Vacancy noted = decide.addNote(id, text);
            return new NotesView(
                    McpViews.idOf(noted),
                    noted.decisions().stream().map(NoteView::from).toList());
        });
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
