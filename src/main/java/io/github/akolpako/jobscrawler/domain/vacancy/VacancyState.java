package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The status of a vacancy with what only that status has: the mark of a card, the fail word of a rejected title, the
 * user's reason to turn the vacancy down, the preparation of the application. A status and data it cannot have do not
 * build.
 */
public sealed interface VacancyState {

    VacancyStatus status();

    /** Whether the user can take the decision back to {@code new}: shortlisted, or rejected before any preparation. */
    default boolean goesBackToReview() {
        return this instanceof Plain(VacancyStatus status) && status == VacancyStatus.SHORTLISTED
                || this instanceof Rejected rejected && rejected.preparation() == null;
    }

    /** The state of {@code status}, which carries nothing of its own. */
    static VacancyState of(VacancyStatus status) {
        return status == VacancyStatus.DISCOVERED ? new Discovered(null) : new Plain(status);
    }

    /**
     * A status without data of its own.
     *
     * @param status one of {@link #STATUSES}
     */
    record Plain(VacancyStatus status) implements VacancyState {

        /** The statuses that carry nothing of their own. */
        public static final Set<VacancyStatus> STATUSES = EnumSet.of(
                VacancyStatus.FETCHED,
                VacancyStatus.PASSED,
                VacancyStatus.FILTERED,
                VacancyStatus.NEW,
                VacancyStatus.SHORTLISTED);

        public Plain {
            Objects.requireNonNull(status, "status");
            if (!STATUSES.contains(status)) {
                throw new IllegalArgumentException("A vacancy " + status + " carries data of its status");
            }
        }
    }

    /**
     * Waits for its text.
     *
     * @param card what is known about its card; {@code null} for a card not judged
     */
    record Discovered(@Nullable CardMark card) implements VacancyState {

        @Override
        public VacancyStatus status() {
            return VacancyStatus.DISCOVERED;
        }
    }

    /**
     * Rejected by the title rules.
     *
     * @param failWord the fail word that rejected the title, as the rules spell it; {@code null} for a title without
     *                 a pass word, which no fail word was needed for
     */
    record TitleRejected(@Nullable String failWord) implements VacancyState {

        @Override
        public VacancyStatus status() {
            return VacancyStatus.TITLE_REJECTED;
        }
    }

    /**
     * The user turned the vacancy down. The vacancy keeps the reason's key and label, so it reads the same after the
     * criteria change.
     *
     * @param reason      the key of the reason, see {@link RejectReason}
     * @param label       the label of the reason; {@code null} for a vacancy rejected before reasons had
     *                    labels, which stored the key only
     * @param preparation the preparation of a vacancy turned down while it was being prepared; {@code null} when
     *                    there was none
     */
    record Rejected(
            String reason, @Nullable String label, @Nullable Preparation preparation) implements VacancyState {

        public Rejected {
            Texts.requireNonBlank(reason, "reason");
        }

        @Override
        public VacancyStatus status() {
            return VacancyStatus.REJECTED;
        }
    }

    /** The skill is preparing the application. */
    record Preparing(Preparation preparation) implements VacancyState {

        public Preparing {
            Objects.requireNonNull(preparation, "preparation");
        }

        @Override
        public VacancyStatus status() {
            return VacancyStatus.PREPARING;
        }
    }

    /** The application is ready to send. */
    record Prepared(Preparation preparation) implements VacancyState {

        public Prepared {
            Objects.requireNonNull(preparation, "preparation");
        }

        @Override
        public VacancyStatus status() {
            return VacancyStatus.PREPARED;
        }
    }

    /**
     * The user sent the application.
     *
     * @param preparation {@code null} when the user applied without the skill preparing the application
     */
    record Applied(@Nullable Preparation preparation) implements VacancyState {

        @Override
        public VacancyStatus status() {
            return VacancyStatus.APPLIED;
        }
    }

    /**
     * The employer took the vacancy down, or no site showed it any more before its text was downloaded.
     *
     * @param preparation the preparation of a vacancy taken down while it was being prepared; {@code null} when
     *                    there was none
     * @param reason      why it closed; a vacancy closed as {@link ClosedReason#UNSEEN} never had a preparation
     */
    record Closed(@Nullable Preparation preparation, ClosedReason reason) implements VacancyState {

        public Closed {
            Objects.requireNonNull(reason, "reason");
            if (reason == ClosedReason.UNSEEN && preparation != null) {
                throw new IllegalArgumentException("A vacancy closed unseen has no preparation");
            }
        }

        @Override
        public VacancyStatus status() {
            return VacancyStatus.CLOSED;
        }
    }

    /**
     * Merged into vacancy {@code primaryId}, the earlier vacancy it repeats. The primary is never merged itself: the
     * vacancies merged into one primary form a star.
     */
    record Merged(String primaryId) implements VacancyState {

        public Merged {
            Texts.requireNonBlank(primaryId, "primaryId");
        }

        @Override
        public VacancyStatus status() {
            return VacancyStatus.MERGED;
        }
    }
}
