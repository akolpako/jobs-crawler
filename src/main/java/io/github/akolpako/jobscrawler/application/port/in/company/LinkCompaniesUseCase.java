package io.github.akolpako.jobscrawler.application.port.in.company;

/**
 * Gives a company to the vacancies stored before collecting linked them to one: without it the rating
 * writes no brief, and a block, a watch and red flags do not reach them.
 */
public interface LinkCompaniesUseCase {

    /**
     * Finds or creates the company of every vacancy that names its employer but has no company, as collecting does,
     * and carries the company's block over to it. Safe to run on several instances at once and again: a
     * vacancy linked meanwhile is left alone.
     *
     * @return how many vacancies got a company
     */
    int linkVacancies();
}
