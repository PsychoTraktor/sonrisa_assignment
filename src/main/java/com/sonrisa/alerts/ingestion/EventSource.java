package com.sonrisa.alerts.ingestion;

import com.sonrisa.alerts.domain.Event;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

/**
 * One pluggable event feed (USGS earthquakes today; markets/news later -
 * see 02-plan.md §5). Adding a source means implementing this interface and
 * registering it as a bean; no change to the matcher or dispatcher.
 *
 * @param <R> the source's own raw payload shape - kept generic so poll() and
 *            normalize() stay independently unit-testable per source, while
 *            external callers (the poller, T-06) only ever see {@link Event}.
 */
public interface EventSource<R> {

    /** The alert_rules.category this source produces events for, e.g. "earthquake". */
    String category();

    /** Fetches raw events reported since the given instant. No normalization yet. */
    List<R> poll(Instant since);

    /** Maps one raw event to the canonical, persistable Event shape. */
    Event normalize(R raw);

    /** Convenience for callers that just want ready-to-persist events. */
    default List<Event> fetchNormalizedEvents(Instant since) {
        return poll(since).stream()
                .map(this::normalize)
                .collect(Collectors.toList());
    }
}
