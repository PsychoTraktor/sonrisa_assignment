package com.sonrisa.alerts.ingestion;

import com.sonrisa.alerts.delivery.Dispatcher;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.Notification;
import com.sonrisa.alerts.matching.Matcher;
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
 * results, persists new events, and - for each genuinely new event - runs
 * it through the Matcher and Dispatcher: the full ingestion -> matching ->
 * dispatch pipeline from 02-plan.md §2, in one scheduled pass. This is the
 * one place that already knows "this event is new, not a duplicate," so
 * it's the natural wiring point rather than a separate orchestrator class
 * (see docs/03-tasks.md T-10's deviation note). Dedup itself is still
 * enforced at the DB layer (events(source, external_id) unique constraint,
 * T-02); this class only needs to not let one duplicate, one source's
 * failure, or one event's match/dispatch failure take down the rest of the
 * poll cycle.
 */
@Component
public class EventPoller {

    private static final Logger log = LoggerFactory.getLogger(EventPoller.class);
    private static final Duration INITIAL_LOOKBACK = Duration.ofDays(1);

    private final List<EventSource<?>> sources;
    private final EventRepository eventRepository;
    private final Matcher matcher;
    private final Dispatcher dispatcher;
    private final Clock clock;
    private final Map<String, Instant> lastPolledAt = new ConcurrentHashMap<>();

    public EventPoller(List<EventSource<?>> sources,
                        EventRepository eventRepository,
                        Matcher matcher,
                        Dispatcher dispatcher,
                        Clock clock) {
        this.sources = sources;
        this.eventRepository = eventRepository;
        this.matcher = matcher;
        this.dispatcher = dispatcher;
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
            Event saved = eventRepository.save(event);
            matchAndDispatch(saved);
        } catch (DataIntegrityViolationException e) {
            log.debug("Event already ingested, skipping: source={} externalId={}",
                    event.getSource(), event.getExternalId());
        }
    }

    private void matchAndDispatch(Event event) {
        List<Notification> notifications;
        try {
            notifications = matcher.match(event);
        } catch (Exception e) {
            log.error("Matching failed for event {} (source={}, externalId={}): {}",
                    event.getId(), event.getSource(), event.getExternalId(), e.getMessage(), e);
            return;
        }

        for (Notification notification : notifications) {
            try {
                dispatcher.dispatch(notification);
            } catch (Exception e) {
                log.error("Dispatch failed for notification {}: {}", notification.getId(), e.getMessage(), e);
            }
        }
    }
}
