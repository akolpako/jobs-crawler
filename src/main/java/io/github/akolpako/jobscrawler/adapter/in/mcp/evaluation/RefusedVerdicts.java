package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpRefusal;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.VerdictsRefusedException;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.util.List;

/** The words of a refusal of verdicts in a call whose answers on places were taken. */
final class RefusedVerdicts {

    private RefusedVerdicts() {}

    /** For the agent: why, what became of each place and what to send again. */
    static Message answer(VerdictsRefusedException refusal) {
        List<String> stored =
                stored(refusal).stream().map(place -> "\"" + place.key() + "\"").toList();
        List<String> refused = refused(refusal).stream()
                .map(place -> "\n- \"" + place.key() + "\": "
                        + PlaceOutcomeView.from(place).refused())
                .toList();
        return McpRefusal.VERDICTS_REFUSED.with(
                headline(refusal),
                refusal.message(),
                orNone(String.join(", ", stored)),
                orNone(String.join("", refused)),
                whatToSend(refusal));
    }

    /** For the filter record: counts in place of the places and their reasons, which hold texts of the sites. */
    static Message record(VerdictsRefusedException refusal) {
        return McpRefusal.VERDICTS_REFUSED_RECORD.with(
                headline(refusal),
                refusal.message(),
                stored(refusal).size(),
                refused(refusal).size());
    }

    private static List<SpellingOutcome> stored(VerdictsRefusedException refusal) {
        return refusal.places().stream().filter(RefusedVerdicts::isStored).toList();
    }

    private static List<SpellingOutcome> refused(VerdictsRefusedException refusal) {
        return refusal.places().stream().filter(place -> !isStored(place)).toList();
    }

    private static boolean isStored(SpellingOutcome place) {
        return switch (place) {
            case SpellingOutcome.Marked _, SpellingOutcome.AlreadyAnswered _ -> true;
            case SpellingOutcome.Refused _, SpellingOutcome.NotHeld _ -> false;
        };
    }

    private static Object orNone(String list) {
        return list.isEmpty() ? McpRefusal.NONE.with() : list;
    }

    private static Message headline(VerdictsRefusedException refusal) {
        return refusal.noneStored() ? McpRefusal.NO_VERDICT_STORED.with() : McpRefusal.VERDICTS_PARTLY_STORED.with();
    }

    private static Message whatToSend(VerdictsRefusedException refusal) {
        if (refusal.batchDropped()) {
            return McpRefusal.SEND_REFUSED_PLACES_ALONE.with();
        }
        return refusal.noneStored() ? McpRefusal.SEND_VERDICTS_AGAIN.with() : McpRefusal.SEND_UNSTORED_VERDICTS.with();
    }
}
