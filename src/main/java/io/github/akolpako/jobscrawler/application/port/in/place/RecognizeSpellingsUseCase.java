package io.github.akolpako.jobscrawler.application.port.in.place;

/** Gives waiting spellings the places the server's own directory has for them, without an agent. */
public interface RecognizeSpellingsUseCase {

    /**
     * Marks every waiting spelling the directory leaves no doubt about in the countries of search, those of the
     * sources switched on, and gives its vacancies the place. Decisions of the user and the agent stay, and so do
     * spellings a batch holds. Then takes back the marks "possibly the same" between places the directory knows as
     * different towns; it adds none to a place without one and merges nothing. A failure is logged and leaves the
     * spellings waiting and the marks as they were. Safe to run on several instances at once and again.
     */
    void recognizeWaiting();
}
