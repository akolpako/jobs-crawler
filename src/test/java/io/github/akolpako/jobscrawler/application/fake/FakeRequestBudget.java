package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reserved counts in a map. Every call is logged as {@code <source> <day> <granted>} for tests of batching. */
public final class FakeRequestBudget implements RequestBudget {

    private final Map<String, Integer> reserved = new HashMap<>();
    private final List<String> reservations = new ArrayList<>();

    @Override
    public int reserve(String source, LocalDate day, int wanted, int limit) {
        if (wanted < 1 || limit < 1) {
            throw new IllegalArgumentException("wanted and limit must be positive");
        }
        String key = source + ":" + day;
        int before = reserved.getOrDefault(key, 0);
        int after = Math.max(before, Math.min(limit, before + wanted));
        reserved.put(key, after);
        reservations.add(source + " " + day + " " + (after - before));
        return after - before;
    }

    @Override
    public void giveBack(String source, LocalDate day, int unused) {
        if (unused < 1) {
            throw new IllegalArgumentException("unused must be positive");
        }
        reserved.computeIfPresent(source + ":" + day, (key, count) -> Math.max(0, count - unused));
    }

    @Override
    public int reserved(String source, LocalDate day) {
        return reserved.getOrDefault(source + ":" + day, 0);
    }

    @Override
    public void clear(String source, LocalDate day) {
        reserved.computeIfPresent(source + ":" + day, (key, count) -> 0);
    }

    public List<String> reservations() {
        return List.copyOf(reservations);
    }
}
