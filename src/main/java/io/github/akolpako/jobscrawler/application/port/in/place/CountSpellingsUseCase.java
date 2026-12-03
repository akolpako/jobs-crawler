package io.github.akolpako.jobscrawler.application.port.in.place;

/** How much is left for the agent to mark. */
public interface CountSpellingsUseCase {

    /**
     * How many spellings wait for the agent, handed to a batch or not. Only spellings of vacancies compared for
     * duplicates count: one that only title-rejected vacancies or those of blocked companies have is never handed
     * out.
     */
    long waitingForAgent();
}
