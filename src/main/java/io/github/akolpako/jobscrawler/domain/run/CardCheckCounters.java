package io.github.akolpako.jobscrawler.domain.run;

/**
 * What became of the cards of a card check.
 *
 * @param judged     cards a verdict was stored for, the rejected and deferred ones included
 * @param rejected   cards filtered without their text
 * @param deferred   cards whose text waits behind the others
 * @param unanswered cards sent that got no verdict; they stay unjudged
 */
public record CardCheckCounters(int judged, int rejected, int deferred, int unanswered) {

    public static final CardCheckCounters ZERO = new CardCheckCounters(0, 0, 0, 0);

    public CardCheckCounters {
        if (judged < 0 || rejected < 0 || deferred < 0 || unanswered < 0 || rejected + deferred > judged) {
            throw new IllegalArgumentException("Counters of a card check do not add up: judged " + judged
                    + ", rejected " + rejected + ", deferred " + deferred + ", unanswered " + unanswered);
        }
    }

    public CardCheckCounters plus(CardCheckCounters more) {
        return new CardCheckCounters(
                judged + more.judged, rejected + more.rejected, deferred + more.deferred, unanswered + more.unanswered);
    }
}
