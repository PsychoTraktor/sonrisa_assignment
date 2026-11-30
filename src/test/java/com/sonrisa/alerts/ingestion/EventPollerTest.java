package com.sonrisa.alerts.ingestion;

import com.sonrisa.alerts.delivery.Dispatcher;
import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.Notification;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.matching.Matcher;
import com.sonrisa.alerts.repository.EventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Exercises EventPoller's dedup/resilience logic, and (since T-10) the
 * matching/dispatch wiring, with mocked dependencies - standing in for the
 * real DB unique-constraint behavior while Testcontainers is blocked in
 * this environment (see docs/ai-log.md). What this does NOT verify: that
 * Postgres's actual unique constraint fires on a real duplicate insert, or
 * a real end-to-end Slack delivery - both covered manually in
 * docs/03-tasks.md / docs/ai-log.md (T-06 and T-10 respectively).
 */
@ExtendWith(MockitoExtension.class)
class EventPollerTest {

    @Mock
    EventSource<Object> earthquakeSource;

    @Mock
    EventRepository eventRepository;

    @Mock
    Matcher matcher;

    @Mock
    Dispatcher dispatcher;

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2024-06-01T00:00:00Z"), ZoneOffset.UTC);

    private EventPoller poller(EventSource<?>... sources) {
        return new EventPoller(List.of(sources), eventRepository, matcher, dispatcher, FIXED_CLOCK);
    }

    @Test
    void savesNewEventsAndSkipsDuplicatesWithoutFailingTheRestOfTheBatch() {
        Event duplicate = new Event("usgs", "us0001", "earthquake", Map.of(), Instant.now());
        Event fresh = new Event("usgs", "us0002", "earthquake", Map.of(), Instant.now());

        given(earthquakeSource.category()).willReturn("earthquake");
        given(earthquakeSource.fetchNormalizedEvents(any())).willReturn(List.of(duplicate, fresh));
        given(eventRepository.save(duplicate)).willThrow(new DataIntegrityViolationException("duplicate key"));
        given(eventRepository.save(fresh)).willReturn(fresh);

        poller(earthquakeSource).pollAll(); // must not throw despite the duplicate

        verify(eventRepository).save(duplicate);
        verify(eventRepository).save(fresh);
    }

    @Test
    void oneSourceFailingDoesNotPreventOtherSourcesFromBeingPolled() {
        EventSource<Object> failingSource = org.mockito.Mockito.mock(EventSource.class);
        given(failingSource.category()).willReturn("markets");
        given(failingSource.fetchNormalizedEvents(any())).willThrow(new RuntimeException("feed unreachable"));

        Event fresh = new Event("usgs", "us0003", "earthquake", Map.of(), Instant.now());
        given(earthquakeSource.category()).willReturn("earthquake");
        given(earthquakeSource.fetchNormalizedEvents(any())).willReturn(List.of(fresh));

        poller(failingSource, earthquakeSource).pollAll(); // must not throw despite the failing source

        verify(eventRepository).save(fresh);
    }

    @Test
    void newlySavedEventIsMatchedAndEachMatchIsDispatched() {
        Event fresh = new Event("usgs", "us0004", "earthquake", Map.of("magnitude", 4.2), Instant.now());
        User user = new User("Demo User", "demo@sonrisa.local", false);
        AlertRule rule = new AlertRule(user, "earthquake", Map.of("minMagnitude", 1.0));
        Notification notification = new Notification(rule, fresh, user);

        given(earthquakeSource.category()).willReturn("earthquake");
        given(earthquakeSource.fetchNormalizedEvents(any())).willReturn(List.of(fresh));
        given(eventRepository.save(fresh)).willReturn(fresh);
        given(matcher.match(fresh)).willReturn(List.of(notification));

        poller(earthquakeSource).pollAll();

        verify(matcher).match(fresh);
        verify(dispatcher).dispatch(notification);
    }

    @Test
    void duplicateEventIsNeverMatchedOrDispatched() {
        Event duplicate = new Event("usgs", "us0005", "earthquake", Map.of(), Instant.now());

        given(earthquakeSource.category()).willReturn("earthquake");
        given(earthquakeSource.fetchNormalizedEvents(any())).willReturn(List.of(duplicate));
        given(eventRepository.save(duplicate)).willThrow(new DataIntegrityViolationException("duplicate key"));

        poller(earthquakeSource).pollAll();

        verify(matcher, never()).match(any());
        verify(dispatcher, never()).dispatch(any());
    }

    @Test
    void largeBatchWithManyDuplicatesInterspersedSavesOnlyTheGenuinelyNewOnes() {
        // T-19 "under load": a real USGS poll can return dozens of features
        // in one response, some already ingested. 30 events, every third one
        // a duplicate - proves dedup holds at volume, not just for 1-2 events.
        List<Event> batch = new java.util.ArrayList<>();
        for (int i = 0; i < 30; i++) {
            batch.add(new Event("usgs", "us" + i, "earthquake", Map.of(), Instant.now()));
        }

        given(earthquakeSource.category()).willReturn("earthquake");
        given(earthquakeSource.fetchNormalizedEvents(any())).willReturn(batch);

        int expectedNew = 0;
        for (int i = 0; i < batch.size(); i++) {
            Event event = batch.get(i);
            if (i % 3 == 0) {
                given(eventRepository.save(event)).willThrow(new DataIntegrityViolationException("duplicate key"));
            } else {
                given(eventRepository.save(event)).willReturn(event);
                expectedNew++;
            }
        }

        poller(earthquakeSource).pollAll(); // must not throw despite 10 duplicates mixed into the batch

        verify(eventRepository, org.mockito.Mockito.times(30)).save(any());
        verify(matcher, org.mockito.Mockito.times(expectedNew)).match(any());
    }

    @Test
    void matchingFailureForOneEventDoesNotPreventTheRestOfTheBatch() {
        Event broken = new Event("usgs", "us0006", "earthquake", Map.of(), Instant.now());
        Event fine = new Event("usgs", "us0007", "earthquake", Map.of(), Instant.now());

        given(earthquakeSource.category()).willReturn("earthquake");
        given(earthquakeSource.fetchNormalizedEvents(any())).willReturn(List.of(broken, fine));
        given(eventRepository.save(broken)).willReturn(broken);
        given(eventRepository.save(fine)).willReturn(fine);
        given(matcher.match(broken)).willThrow(new RuntimeException("matcher blew up"));
        given(matcher.match(fine)).willReturn(List.of());

        poller(earthquakeSource).pollAll(); // must not throw despite the matching failure

        verify(matcher).match(fine);
    }
}
