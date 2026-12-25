package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus.Blocker;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.AiTaskName;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;

/** Why a run of the built-in evaluation cannot start now. */
sealed interface StartObstacle {

    Blocker blocker();

    /** What a request to start answers with. */
    RuntimeException refusal();

    /** The user gave the stage to the agent. */
    record ByAgent() implements StartObstacle {

        @Override
        public Blocker blocker() {
            return Blocker.BY_AGENT;
        }

        @Override
        public RuntimeException refusal() {
            return new IllegalTransitionException(BuiltInRefusal.BY_AGENT.with());
        }
    }

    record KeyMissing(ProviderKind provider) implements StartObstacle {

        @Override
        public Blocker blocker() {
            return Blocker.KEY_MISSING;
        }

        @Override
        public RuntimeException refusal() {
            return new InvalidValueException(ModelRefusal.KEY_MISSING.with(provider.display()));
        }
    }

    /** Nothing is chosen for a task the stage does not work without. */
    record TaskWithoutModel(AiTask task) implements StartObstacle {

        @Override
        public Blocker blocker() {
            return Blocker.TASK_WITHOUT_MODEL;
        }

        @Override
        public RuntimeException refusal() {
            return new InvalidValueException(ModelRefusal.TASK_WITHOUT_MODEL.with(AiTaskName.of(task)));
        }
    }

    /** The run has a limit by money and the server knows no price of a model of it. */
    record Unpriced(ModelRef model) implements StartObstacle {

        @Override
        public Blocker blocker() {
            return Blocker.PRICE_UNKNOWN;
        }

        @Override
        public RuntimeException refusal() {
            return new InvalidValueException(ModelRefusal.PRICE_UNKNOWN.with(model.model()));
        }
    }

    record NothingWaits() implements StartObstacle {

        @Override
        public Blocker blocker() {
            return Blocker.NOTHING_WAITS;
        }

        @Override
        public RuntimeException refusal() {
            return new IllegalTransitionException(BuiltInRefusal.NOTHING_WAITS.with());
        }
    }
}
