package io.github.akolpako.jobscrawler.application.port.out.collect;

/**
 * Hears what a site answered to the requests of one collection run. An attempt whose request gets no answer is not
 * reported; an answer is, whatever its status and whether or not the source can use it.
 */
public interface AnswerLog {

    /** For requests outside a collection run, which nobody records. */
    AnswerLog NONE = answer -> {};

    /**
     * Reports the answer to the request being sent, as soon as it is read. A request to another host, such as the
     * employer's page, is not reported.
     */
    void answered(SiteAnswer answer);
}
