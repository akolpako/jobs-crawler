package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.DuplicateApplicationException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/** Refuses a second application to one vacancy and a common registration key, as the indexes of the store do. */
public final class FakeApplicationRepository implements ApplicationRepository {

    private final List<Application> applications = new ArrayList<>();
    private int nextId = 1;

    @Override
    public Application insert(Application application) {
        if (application.id() != null) {
            throw new IllegalArgumentException("Application " + application.id() + " is already stored");
        }
        if (application.version() != null) {
            throw new IllegalArgumentException("A new application has no version");
        }
        requireUnique(application, null);
        Application stored = stored(application, "a" + nextId++, 0L);
        applications.add(stored);
        return stored;
    }

    @Override
    public Application update(Application application) {
        String id = application.id();
        if (id == null) {
            throw new IllegalArgumentException("Application is not stored yet");
        }
        Long version = application.version();
        if (version == null) {
            throw new IllegalArgumentException("Application " + id + " has no version");
        }
        int index = indexOf(id);
        if (index < 0 || !version.equals(applications.get(index).version())) {
            throw new ConcurrentUpdateException(StoreRefusal.APPLICATION_CHANGED.with(id));
        }
        requireUnique(application, id);
        Application stored = stored(application, id, version + 1);
        applications.set(index, stored);
        return stored;
    }

    @Override
    public Optional<Application> findById(String id) {
        return applications.stream()
                .filter(application -> id.equals(application.id()))
                .findFirst();
    }

    @Override
    public List<Application> findAll() {
        return find(application -> true);
    }

    @Override
    public Optional<Application> findByVacancyId(String vacancyId) {
        return applications.stream()
                .filter(application -> vacancyId.equals(application.vacancyId()))
                .findFirst();
    }

    @Override
    public List<Application> findByCompanyId(String companyId) {
        return find(application -> companyId.equals(application.companyId()));
    }

    @Override
    public int moveToCompany(String fromCompanyId, String toCompanyId) {
        int moved = 0;
        for (int i = 0; i < applications.size(); i++) {
            Application application = applications.get(i);
            Long version = application.version();
            if (fromCompanyId.equals(application.companyId()) && version != null) {
                applications.set(
                        i,
                        new Application(
                                application.id(),
                                application.company(),
                                toCompanyId,
                                application.role(),
                                application.vacancyId(),
                                application.link(),
                                application.appliedAt(),
                                application.channel(),
                                application.salary(),
                                application.notePath(),
                                application.files(),
                                application.events(),
                                version + 1));
                moved++;
            }
        }
        return moved;
    }

    private void requireUnique(Application application, @Nullable String ownId) {
        String vacancyId = application.vacancyId();
        List<String> keys = application.registrationKeys();
        boolean taken = applications.stream()
                .filter(other -> other.id() != null && !other.id().equals(ownId))
                .anyMatch(other -> vacancyId != null && vacancyId.equals(other.vacancyId())
                        || other.registrationKeys().stream().anyMatch(keys::contains));
        if (taken) {
            throw DuplicateApplicationException.of(application);
        }
    }

    private int indexOf(String id) {
        for (int i = 0; i < applications.size(); i++) {
            if (id.equals(applications.get(i).id())) {
                return i;
            }
        }
        return -1;
    }

    private static Application stored(Application application, String id, long version) {
        return new Application(
                id,
                application.company(),
                application.companyId(),
                application.role(),
                application.vacancyId(),
                application.link(),
                application.appliedAt(),
                application.channel(),
                application.salary(),
                application.notePath(),
                application.files(),
                application.events(),
                version);
    }

    /** Newest first; of two on the same day the later inserted first, as Mongo orders by object id. */
    private List<Application> find(Predicate<Application> filter) {
        List<Application> found =
                new ArrayList<>(applications.stream().filter(filter).toList());
        Collections.reverse(found);
        found.sort(Comparator.comparing(Application::appliedAt).reversed());
        return List.copyOf(found);
    }
}
