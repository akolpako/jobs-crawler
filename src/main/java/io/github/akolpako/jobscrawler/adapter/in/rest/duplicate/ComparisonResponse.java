package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import java.util.List;

/**
 * Two texts side by side as the check for duplicates compares them.
 *
 * @param containment the shingles in common over those of the shorter text, from 0 to 1
 * @param lengthRatio the shingles of the shorter text over those of the longer, from 0 to 1
 * @param words       the compared words of the vacancy and of the other one
 */
record ComparisonResponse(
        ComparedSideBody vacancy,
        ComparedSideBody other,
        double containment,
        double lengthRatio,
        double jaccard,
        List<Integer> words) {}
