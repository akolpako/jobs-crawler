package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.vacancy.EvaluatedVacancy;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.TitleRejection;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.Waiting;
import io.github.akolpako.jobscrawler.domain.config.StoredTitle;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public abstract class ForwardingVacancyRepository implements VacancyRepository {

    private final VacancyRepository delegate;

    protected ForwardingVacancyRepository(VacancyRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Vacancy insert(Vacancy vacancy) {
        return delegate.insert(vacancy);
    }

    @Override
    public Vacancy update(Vacancy vacancy) {
        return delegate.update(vacancy);
    }

    @Override
    public Optional<Vacancy> findById(String id) {
        return delegate.findById(id);
    }

    @Override
    public List<Vacancy> findByCompanyId(String companyId) {
        return delegate.findByCompanyId(companyId);
    }

    @Override
    public List<Vacancy> findClosedUnseen(String source, Collection<String> externalIds) {
        return delegate.findClosedUnseen(source, externalIds);
    }

    @Override
    public List<Vacancy> findMergedInto(String primaryId) {
        return delegate.findMergedInto(primaryId);
    }

    @Override
    public List<Vacancy> findByIds(Collection<String> ids) {
        return delegate.findByIds(ids);
    }

    @Override
    public List<Vacancy> findLinkedTo(String vacancyId) {
        return delegate.findLinkedTo(vacancyId);
    }

    @Override
    public List<Vacancy> findDuplicates(DuplicateLink.Kind kind) {
        return delegate.findDuplicates(kind);
    }

    @Override
    public List<Vacancy> findByStatus(VacancyStatus status) {
        return delegate.findByStatus(status);
    }

    @Override
    public List<Vacancy> findRejectedSince(Instant since) {
        return delegate.findRejectedSince(since);
    }

    @Override
    public long countByStatus(VacancyStatus status) {
        return delegate.countByStatus(status);
    }

    @Override
    public List<TitleRejection> findTitleRejections() {
        return delegate.findTitleRejections();
    }

    @Override
    public List<StoredTitle> findTitles() {
        return delegate.findTitles();
    }

    @Override
    public List<Vacancy> findWaiting(Waiting waiting, int limit) {
        return delegate.findWaiting(waiting, limit);
    }

    @Override
    public List<Vacancy> findWaitingOfCompanies(Waiting waiting, Collection<String> companyIds) {
        return delegate.findWaitingOfCompanies(waiting, companyIds);
    }

    @Override
    public List<Vacancy> findWaitingScreenedWithOther(Waiting waiting) {
        return delegate.findWaitingScreenedWithOther(waiting);
    }

    @Override
    public boolean anyWaitingScreenedWithSame(Waiting waiting) {
        return delegate.anyWaitingScreenedWithSame(waiting);
    }

    @Override
    public long countLeased(Waiting waiting) {
        return delegate.countLeased(waiting);
    }

    @Override
    public boolean anyLeaseRanOut(VacancyStatus queue, Instant since, Instant now) {
        return delegate.anyLeaseRanOut(queue, since, now);
    }

    @Override
    public List<EvaluatedVacancy> findEvaluatedBefore(Collection<VacancyStatus> statuses, int version) {
        return delegate.findEvaluatedBefore(statuses, version);
    }

    @Override
    public List<String> findUnscoredIds() {
        return delegate.findUnscoredIds();
    }

    @Override
    public List<Vacancy> findWithoutCompany() {
        return delegate.findWithoutCompany();
    }

    @Override
    public List<Vacancy> findByLeaseBatchId(String batchId) {
        return delegate.findByLeaseBatchId(batchId);
    }

    @Override
    public Set<String> findKnownExternalIds(String source, Collection<String> externalIds) {
        return delegate.findKnownExternalIds(source, externalIds);
    }

    @Override
    public void markSeen(String source, Collection<String> externalIds, Instant seenAt) {
        delegate.markSeen(source, externalIds, seenAt);
    }

    @Override
    public void addLogoLinks(String source, Map<String, String> logoByExternalId) {
        delegate.addLogoLinks(source, logoByExternalId);
    }

    @Override
    public void shortenRoles(String source, Map<String, String> roleByExternalId) {
        delegate.shortenRoles(source, roleByExternalId);
    }

    @Override
    public Map<String, String> findLogoLinks(Collection<String> companyIds) {
        return delegate.findLogoLinks(companyIds);
    }

    @Override
    public List<String> findCompaniesWithText(Collection<String> companyIds) {
        return delegate.findCompaniesWithText(companyIds);
    }

    @Override
    public void locate(String placeKey, List<String> placeIds) {
        delegate.locate(placeKey, placeIds);
    }

    @Override
    public void clearPlaces(Collection<String> placeKeys) {
        delegate.clearPlaces(placeKeys);
    }

    @Override
    public Map<String, Long> countBySource(VacancyStatus status) {
        return delegate.countBySource(status);
    }

    @Override
    public Map<String, Long> countByPlace() {
        return delegate.countByPlace();
    }

    @Override
    public Map<String, Long> countByPlaceKeys(Collection<String> placeKeys) {
        return delegate.countByPlaceKeys(placeKeys);
    }

    @Override
    public Map<String, Long> countComparedByPlaceKeys(Collection<String> placeKeys) {
        return delegate.countComparedByPlaceKeys(placeKeys);
    }

    @Override
    public Optional<Vacancy> findLatestComparedByPlaceKey(String placeKey) {
        return delegate.findLatestComparedByPlaceKey(placeKey);
    }

    @Override
    public Optional<Vacancy> findLatestByPlaceKey(String placeKey) {
        return delegate.findLatestByPlaceKey(placeKey);
    }

    @Override
    public List<String> findCities() {
        return delegate.findCities();
    }
}
