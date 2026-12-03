package io.github.akolpako.jobscrawler.domain.config;

import java.util.Comparator;
import java.util.List;

/**
 * What the title rules do to the stored titles, worked out on the fly: every rule word with what it let through or
 * dropped, and the titles that only fail words drop.
 *
 * @param titles     the titles judged
 * @param passing    of those, the titles the rules let through
 * @param pass       every distinct pass word, in the order of the rules
 * @param fail       every distinct fail word, in the order of the rules
 * @param nearPasses the titles dropped only by fail words, by title
 */
public record TitleAudit(
        int titles, int passing, List<PassWordUse> pass, List<FailWordUse> fail, List<NearPass> nearPasses) {

    public TitleAudit {
        pass = List.copyOf(pass);
        fail = List.copyOf(fail);
        nearPasses = List.copyOf(nearPasses);
    }

    public static TitleAudit of(TitleRules rules, List<StoredTitle> titles) {
        List<Judged> judged = titles.stream()
                .map(title -> new Judged(title, rules.check(title.title())))
                .toList();
        List<PassWordUse> pass = rules.pass().stream()
                .distinct()
                .map(word -> passUse(word, judged))
                .toList();
        List<FailWordUse> fail = rules.fail().stream()
                .distinct()
                .map(word -> failUse(word, judged))
                .toList();
        List<NearPass> nearPasses = judged.stream()
                .filter(one -> one.verdict().nearPass())
                .map(one -> new NearPass(
                        one.title().id(),
                        one.title().title(),
                        one.verdict().passWords(),
                        one.verdict().failWords()))
                .sorted(Comparator.comparing(NearPass::title).thenComparing(NearPass::id))
                .toList();
        int passing =
                (int) judged.stream().filter(one -> one.verdict().passed()).count();
        return new TitleAudit(titles.size(), passing, pass, fail, nearPasses);
    }

    private static PassWordUse passUse(String word, List<Judged> judged) {
        List<Judged> passed = judged.stream()
                .filter(one ->
                        one.verdict().passed() && one.verdict().passWords().contains(word))
                .toList();
        int unique = (int) passed.stream()
                .filter(one -> one.verdict().passWords().stream().distinct().count() == 1)
                .count();
        TitleOutcomes outcomes = TitleOutcomes.NONE;
        for (Judged one : passed) {
            outcomes = outcomes.plus(one.title().outcome());
        }
        return new PassWordUse(word, passed.size(), unique, outcomes);
    }

    private static FailWordUse failUse(String word, List<Judged> judged) {
        List<Judged> rejected = judged.stream()
                .filter(one ->
                        one.verdict().nearPass() && one.verdict().failWords().contains(word))
                .toList();
        int sole = (int) rejected.stream()
                .filter(one -> one.verdict().failWords().stream().distinct().count() == 1)
                .count();
        return new FailWordUse(word, rejected.size(), sole);
    }

    private record Judged(StoredTitle title, TitleVerdict verdict) {}
}
