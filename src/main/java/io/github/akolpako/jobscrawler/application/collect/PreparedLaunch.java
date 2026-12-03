package io.github.akolpako.jobscrawler.application.collect;

import java.util.List;

/**
 * A collection ready to launch: the ids of the runs of all its sources and the collections of those that may
 * collect; the others already ended skipped.
 *
 * @param afterwards what runs once the last collection ended, before the collect lock is given back
 */
record PreparedLaunch(List<String> runIds, List<SourceCollection> collections, Runnable afterwards) {}
