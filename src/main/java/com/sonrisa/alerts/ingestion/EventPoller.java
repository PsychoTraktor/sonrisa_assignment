package com.sonrisa.alerts.ingestion;

import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.repository.EventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Calls every registered {@link EventSource} on an interval, normalizes
 * results, and persists new events - see 02-plan.md §6. Dedup is enforced
 * at the DB layer (events(source, external_id) unique constraint, T-02);
 * this class only needs to not let one duplicate (or one source's failure)
 * take down the rest of the poll cycle.
 */
@Component
public class EventPoller {

    private static final Logger log = LoggerFactory.getLogger(EventPoller.class);
    private static final Duration INITIAL_LOOKBACK = Duration.ofDays(1);

    private final List<EventSource<?>> sources;
    private final EventRepository eventRepository;
    private final Clock clock;
    private final Map<String, Instant> lastPolledAt = new ConcurrentHashMap<>();

    public EventPoller(List<EventSource<?>> sources, EventRepository eventRepository, Clock clock) {
        this.sources = sources;
        this.eventRepository = eventRepository;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${ingestion.poll-interval-ms:60000}")
    public void pollAll() {
        for (EventSource<?> source : sources) {
            pollSource(source);
        }
    }

    private void pollSource(EventSource<?> source) {
        Instant since = lastPolledAt.getOrDefault(source.category(), clock.instant().minus(INITIAL_LOOKBACK));
        Instant pollStartedAt = clock.instant();

        try {
            List<Event> events = source.fetchNormalizedEvents(since);
            for (Event event : events) {
                saveIfNew(event);
            }
            lastPolledAt.put(source.category(), pollStartedAt);
        } catch (Exception e) {
            // One source failing (network blip, bad response, ...) must not
            // affect other sources or crash the scheduler. Deliberately not
            // advancing lastPolledAt here, so the failed window is retried.
            log.error("Failed to poll source '{}': {}", source.category(), e.getMessage(), e);
        }
    }

    private void saveIfNew(Event event) {
        try {
            // Each repository call is its own transaction (Spring Data JPA's
            // default), so a constraint violation here only rolls back this
            // one insert - it does not poison the rest of the loop.
            eventRepository.save(event);
        } catch (DataIntegrityViolationException e) {
            log.debug("Event already ingested, skipping: source={} externalId={}",
                    event.getSource(), event.getExternalId());
        }
    }
}
