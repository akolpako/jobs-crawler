package io.github.akolpako.jobscrawler.domain.config;

/** How many vacancies got each {@link TitleOutcome}. */
public record TitleOutcomes(int green, int yellow, int red, int filtered, int unrated) {

    public static final TitleOutcomes NONE = new TitleOutcomes(0, 0, 0, 0, 0);

    /** The same counts with one more vacancy of {@code outcome}. */
    public TitleOutcomes plus(TitleOutcome outcome) {
        return switch (outcome) {
            case GREEN -> new TitleOutcomes(green + 1, yellow, red, filtered, unrated);
            case YELLOW -> new TitleOutcomes(green, yellow + 1, red, filtered, unrated);
            case RED -> new TitleOutcomes(green, yellow, red + 1, filtered, unrated);
            case FILTERED -> new TitleOutcomes(green, yellow, red, filtered + 1, unrated);
            case UNRATED -> new TitleOutcomes(green, yellow, red, filtered, unrated + 1);
        };
    }
}
