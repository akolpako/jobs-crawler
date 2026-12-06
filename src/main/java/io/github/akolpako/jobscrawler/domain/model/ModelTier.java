package io.github.akolpako.jobscrawler.domain.model;

/** How much the user pays for how good a judgement, when the server chooses the models itself. */
public enum ModelTier {
    ECONOMY,
    BALANCED,
    QUALITY;

    /** The tier one above this one; {@code QUALITY} stays itself. */
    public ModelTier stepUp() {
        return switch (this) {
            case ECONOMY -> BALANCED;
            case BALANCED, QUALITY -> QUALITY;
        };
    }
}
