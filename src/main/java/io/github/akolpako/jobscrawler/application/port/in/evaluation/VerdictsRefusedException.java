package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.domain.shared.Localized;
import io.github.akolpako.jobscrawler.domain.shared.LocalizedException;
import java.util.ArrayList;
import java.util.List;

/**
 * The verdicts of a filter call of the agent were refused after its answers on places were taken. The places stay
 * stored, so the refusal carries what became of each. Its message is that of the refusal of the verdicts.
 */
public class VerdictsRefusedException extends LocalizedException {

    private final transient List<SpellingOutcome> places;
    private final boolean noneStored;
    private final boolean batchDropped;

    /**
     * @param refusal    why the verdicts were refused
     * @param noneStored false when the refusal came while the verdicts were being stored
     * @param places     what became of the answers on places
     */
    public <E extends RuntimeException & Localized> VerdictsRefusedException(
            E refusal, boolean noneStored, List<SpellingOutcome> places) {
        super(refusal.message(), refusal);
        this.noneStored = noneStored;
        this.batchDropped = refusal instanceof UnknownBatchException
                || refusal instanceof CriteriaChangedException
                || refusal instanceof CriteriaNotConfiguredException;
        this.places = List.copyOf(places);
    }

    public List<SpellingOutcome> places() {
        return places;
    }

    /** Whether no verdict of the call was stored; otherwise some may be. */
    public boolean noneStored() {
        return noneStored;
    }

    /** Whether the batch takes no verdicts any more. */
    public boolean batchDropped() {
        return batchDropped;
    }

    private VerdictsRefusedException(VerdictsRefusedException refusal, List<SpellingOutcome> places) {
        super(refusal.message(), refusal);
        this.noneStored = refusal.noneStored;
        this.batchDropped = refusal.batchDropped;
        this.places = List.copyOf(places);
    }

    /** This refusal with more answers on places, refused before the call reached the use case. */
    public VerdictsRefusedException and(List<? extends SpellingOutcome> more) {
        List<SpellingOutcome> all = new ArrayList<>(places);
        all.addAll(more);
        return new VerdictsRefusedException(this, all);
    }
}
