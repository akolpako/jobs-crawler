package io.github.akolpako.jobscrawler.application.evaluation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The batches of a measurement: every case once per repeat, the repeats spread over the variants of the rules in
 * turn, the order mixed the same way every time.
 */
final class FilterDeck {

    private static final long SEED = 124;

    private FilterDeck() {}

    /** Vacancies judged by the same rules in one run of the filter; no case is in it twice. */
    record Hand(FilterRules rules, List<FilterCase> cases) {}

    static List<Hand> hands(List<FilterCase> cases, int repeats) {
        Random order = new Random(SEED);
        List<Hand> hands = new ArrayList<>();
        FilterRules[] variants = FilterRules.values();
        for (int variant = 0; variant < variants.length; variant++) {
            List<FilterCase> open = new ArrayList<>();
            for (int repeat = variant; repeat < repeats; repeat += variants.length) {
                for (FilterCase next : mixed(cases, open, order)) {
                    open.add(next);
                    if (open.size() == BuiltInFilter.BATCH) {
                        hands.add(new Hand(variants[variant], List.copyOf(open)));
                        open.clear();
                    }
                }
            }
            if (!open.isEmpty()) {
                hands.add(new Hand(variants[variant], List.copyOf(open)));
            }
        }
        return List.copyOf(hands);
    }

    /** The cases in a random order, those the open batch already has at the end, so that they fall into the next. */
    private static List<FilterCase> mixed(List<FilterCase> cases, List<FilterCase> open, Random order) {
        List<FilterCase> later = new ArrayList<>(cases);
        Collections.shuffle(later, order);
        List<FilterCase> mixed = new ArrayList<>(later);
        mixed.removeAll(open);
        later.retainAll(open);
        mixed.addAll(later);
        return mixed;
    }
}
