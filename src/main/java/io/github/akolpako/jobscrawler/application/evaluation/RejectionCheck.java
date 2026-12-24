package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ClaimAnswer;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionCheckReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RejectionClaim;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Quotes;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * The rejections of one filter answer and what a second look of the model says of each failed rule. A rule stays only
 * when the check says it is broken and names the case of its {@code fail} it breaks; one denied, doubted or left
 * without a usable answer is dropped, since a vacancy wrongly passed costs a rating and one wrongly rejected is lost.
 * A rule the server does not count anyway, because the criteria have no such rejecting rule or the quote is not in the
 * vacancy, is not checked and stays as given: the server refuses or flags it.
 */
final class RejectionCheck {

    private final Map<String, FilterSubmission> rejections = new LinkedHashMap<>();
    private final Map<String, RejectionClaim> claims = new LinkedHashMap<>();
    private final Set<String> open = new HashSet<>();
    private final Set<String> confirmed = new HashSet<>();
    private final Map<String, CallError> errors = new LinkedHashMap<>();
    private List<String> foreign = List.of();
    private @Nullable String wholeProblem;

    /** @param verdicts of the filter's answer, at most one on a vacancy; the passes among them need no check */
    RejectionCheck(Batch batch, List<FilterSubmission> verdicts) {
        Map<String, Vacancy> vacancies =
                batch.vacancies().stream().collect(Collectors.toMap(StageBatches::idOf, vacancy -> vacancy));
        Criteria criteria = batch.criteria().criteria();
        for (FilterSubmission verdict : verdicts) {
            Vacancy vacancy = vacancies.get(verdict.vacancyId());
            if (vacancy != null) {
                claim(verdict, vacancy, criteria, batch.placesOf(vacancy));
            }
        }
        open.addAll(claims.keySet());
    }

    private void claim(FilterSubmission rejection, Vacancy vacancy, Criteria criteria, CityPlaces places) {
        String vacancyId = rejection.vacancyId();
        for (RuleBreach breach : rejection.verdict().rules()) {
            String quote = Objects.requireNonNull(breach.quote(), "a verdict's rule has a quote");
            Optional<Criteria.HardRule> rule =
                    criteria.hardRule(breach.criterion()).filter(Criteria.HardRule::rejects);
            if (rule.isPresent() && vacancy.quoted(quote, places)) {
                String id = String.valueOf(claims.size() + 1);
                claims.put(id, new RejectionClaim(id, vacancyId, rule.get(), quote));
                rejections.put(vacancyId, rejection);
            }
        }
    }

    /** {@code verdicts} without those on the vacancies whose rejection is checked. */
    List<FilterSubmission> withoutRejections(List<FilterSubmission> verdicts) {
        return verdicts.stream()
                .filter(verdict -> !rejections.containsKey(verdict.vacancyId()))
                .toList();
    }

    /** The vacancies whose rejection is checked. */
    List<String> vacancyIds() {
        return List.copyOf(rejections.keySet());
    }

    List<RejectionClaim> claims() {
        return List.copyOf(claims.values());
    }

    /** Whether no claim waits for an answer. */
    boolean settled() {
        return open.isEmpty();
    }

    /** The vacancies with a claim still without a usable answer. */
    List<String> openVacancies() {
        return claims.values().stream()
                .filter(claim -> open.contains(claim.id()))
                .map(RejectionClaim::vacancyId)
                .distinct()
                .toList();
    }

    /** Takes the answers on the claims still open; two answers on one claim confirm it only together. */
    void take(RejectionCheckReply reply) {
        errors.clear();
        foreign = List.of();
        wholeProblem = null;
        switch (reply) {
            case RejectionCheckReply.Malformed malformed -> wholeProblem = malformed.problem();
            case RejectionCheckReply.Answered answered -> {
                foreign = answered.answers().stream()
                        .map(ClaimAnswer::claim)
                        .filter(id -> !claims.containsKey(id))
                        .distinct()
                        .toList();
                Map<String, Boolean> answers = answered.answers().stream()
                        .filter(answer -> open.contains(answer.claim()))
                        .collect(Collectors.toMap(ClaimAnswer::claim, this::confirms, Boolean::logicalAnd));
                answers.forEach((id, broken) -> {
                    open.remove(id);
                    if (broken) {
                        confirmed.add(id);
                    }
                });
                answered.invalid().stream()
                        .filter(part -> open.contains(part.id()))
                        .forEach(this::refuse);
            }
        }
    }

    private boolean confirms(ClaimAnswer answer) {
        RejectionClaim claim = Objects.requireNonNull(claims.get(answer.claim()), "an open claim is a claim");
        String fail = Objects.requireNonNull(claim.rule().fail(), "a claimed rule rejects");
        return answer.breaks() == ClaimAnswer.Breaks.YES && Quotes.foundIn(answer.failCase(), fail);
    }

    private void refuse(InvalidPart part) {
        RejectionClaim claim = Objects.requireNonNull(claims.get(part.id()), "an open claim is a claim");
        errors.putIfAbsent(part.id(), new CallError(claim.vacancyId(), CallErrorKind.PART_SHAPE, part.problem()));
    }

    /** What to ask the model again: the claims still open and what was wrong with their answers. */
    ModelCorrection correction(RejectionCheckReply reply) {
        String whole = wholeProblem;
        if (whole != null) {
            return new ModelCorrection(reply.answer(), whole, null);
        }
        List<String> problems =
                new ArrayList<>(errors.values().stream().map(CallError::problem).toList());
        List<String> left = claims.keySet().stream().filter(open::contains).toList();
        List<String> missing =
                left.stream().filter(id -> !errors.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            problems.add("Give one answer for every claim of the list; missing: " + missing);
        }
        if (!foreign.isEmpty()) {
            problems.add("Not claims of this list: " + foreign);
        }
        return new ModelCorrection(
                reply.answer(),
                String.join("\n", problems),
                left.size() == claims.size() ? null : "the claims " + left);
    }

    /**
     * What the last answer gave, by vacancy: one is accepted when all its claims have a usable answer.
     *
     * @param asked the vacancies with an open claim when the call was made
     */
    CallOutcome outcome(List<String> asked, RejectionCheckReply reply) {
        List<String> left = openVacancies();
        String whole = wholeProblem;
        List<CallError> refused = whole != null
                ? left.stream()
                        .map(id -> new CallError(id, CallErrorKind.WHOLE_ANSWER, whole))
                        .toList()
                : List.copyOf(errors.values());
        Set<String> explained = refused.stream().map(CallError::vacancyId).collect(Collectors.toSet());
        int returned = switch (reply) {
            case RejectionCheckReply.Malformed _ -> 0;
            case RejectionCheckReply.Answered answered ->
                answered.answers().size() + answered.invalid().size();
        };
        return new CallOutcome(
                asked,
                returned,
                asked.stream().filter(id -> !left.contains(id)).toList(),
                refused,
                left.stream().filter(id -> !explained.contains(id)).toList(),
                List.of(),
                PlacesOutcome.NONE);
    }

    /** The checked verdicts without the rules that were not confirmed; one left without a rule is a pass. */
    List<FilterSubmission> verdicts() {
        return rejections.values().stream().map(this::confirmedOnly).toList();
    }

    private FilterSubmission confirmedOnly(FilterSubmission rejection) {
        FilterVerdict given = rejection.verdict();
        Set<String> dropped = claims.values().stream()
                .filter(claim -> claim.vacancyId().equals(rejection.vacancyId()) && !confirmed.contains(claim.id()))
                .map(claim -> claim.rule().key())
                .collect(Collectors.toSet());
        List<RuleBreach> rules = given.rules().stream()
                .filter(breach -> !dropped.contains(breach.criterion()))
                .toList();
        return new FilterSubmission(
                rejection.vacancyId(),
                rejection.role(),
                new FilterVerdict(rules.isEmpty() ? Verdict.PASS : Verdict.REJECT, rules, given.marks()));
    }
}
