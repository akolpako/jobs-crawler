package io.github.akolpako.jobscrawler.application.port.in.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyEdit;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** What the user changes in a company and what follows for its vacancies. */
public interface ManageCompaniesUseCase {

    /**
     * Replaces a stored company and carries its block over to its vacancies. Blocking filters out those waiting for
     * the text or the evaluation ({@code discovered}, {@code fetched}, {@code passed}); unblocking returns them. A
     * watch changes no vacancy: the review shows the rated vacancies of a watched company in the watch list instead of
     * their bands, from the company.
     *
     * @return the stored company
     * @throws UnknownCompanyException  when no company has its id
     * @throws IllegalArgumentException when the company has no id
     */
    Company update(Company company);

    /**
     * Saves what the agent found about a company: the brief, checked today, and the findings that come with it.
     * The company is read again and written with retries, so a concurrent change of the user is kept; the agent's
     * findings replace the stored ones.
     *
     * @return the stored company
     * @throws UnknownCompanyException when no company has the id
     */
    Company saveBrief(String companyId, BriefUpdate brief);

    /**
     * Sets the date before which the user should not apply to the company again; vacancies becoming
     * {@code new} until then get the {@code reapply_wait} flag.
     *
     * @param date {@code null} to lift the wait
     * @return the stored company
     * @throws UnknownCompanyException when no company has the id
     */
    Company setReapplyAfter(String companyId, @Nullable LocalDate date);

    /**
     * Stores a company the user adds by hand.
     *
     * @return the stored company
     * @throws io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException when a company with the
     *         same name is stored
     * @throws InvalidValueException when the name or an alias is blank
     */
    Company create(CompanyEdit edit);

    /**
     * Changes the user's fields of a stored company over the version the user read, and carries a block
     * over to its vacancies as {@link #update(Company)} does. The agent's findings stay.
     *
     * @return the stored company
     * @throws UnknownCompanyException  when no company has the id
     * @throws io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException when the stored company
     *         has another version
     * @throws io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException when another company has
     *         the new name
     */
    Company edit(String companyId, CompanyEdit edit, long version);

    /**
     * Merges {@code mergedId}, a second record of the same company, into {@code keepId}: its name and
     * aliases become aliases of the kept one, its vacancies and applications move over and it is removed. The kept
     * company's block then applies to the moved vacancies, and its watch to how the review shows them. Safe to repeat after a failure midway.
     *
     * @return the kept company as stored
     * @throws UnknownCompanyException  when either company is not stored
     * @throws InvalidValueException when both ids are the same
     */
    Company merge(String keepId, String mergedId);
}
