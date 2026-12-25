package io.github.akolpako.jobscrawler.application.port.in.model;

public interface RecordAgentCallUseCase {

    /** Notes that an agent has called the server now. It never fails the call: a failed write is only logged. */
    void agentCalled();
}
