package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.domain.tracker.Application;
import java.util.Objects;

/** The application a page of the list is built around. */
public sealed interface ApplicationAnchor {

    boolean marks(Application application);

    /** By the id of the application. */
    record ById(String id) implements ApplicationAnchor {

        public ById {
            Objects.requireNonNull(id, "id");
        }

        @Override
        public boolean marks(Application application) {
            return id.equals(application.id());
        }
    }

    /** By the vacancy of the pipeline the application was sent for. */
    record ByVacancy(String vacancyId) implements ApplicationAnchor {

        public ByVacancy {
            Objects.requireNonNull(vacancyId, "vacancyId");
        }

        @Override
        public boolean marks(Application application) {
            return vacancyId.equals(application.vacancyId());
        }
    }
}
