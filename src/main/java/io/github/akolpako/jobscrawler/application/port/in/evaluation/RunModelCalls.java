package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.RecordedCall;
import java.util.List;

/**
 * The model calls of one run.
 *
 * @param calls   earliest first
 * @param retries the calls that asked again, by stage and reason
 */
public record RunModelCalls(List<RecordedCall> calls, List<Retries> retries) {

    public RunModelCalls {
        calls = List.copyOf(calls);
        retries = List.copyOf(retries);
    }
}
