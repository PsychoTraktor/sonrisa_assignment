package com.sonrisa.alerts.ingestion;

import com.sonrisa.alerts.domain.Event;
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
import static org.mockito.Mockito.verify;

/**
 * Exercises EventPoller's dedup/resilience logic with a mocked
 * EventRepository - standing in for the real DB unique-constraint behavior
 * while Testcontainers is blocked in this environment (see docs/ai-log.md).
 * What this does NOT verify: that Postgres's actual unique constraint fires
 * on a real duplicate insert - that's covered manually in docs/03-tasks.md.
 */
@ExtendWith(MockitoExtension.class)
class EventPollerTest {

    @Mock
    EventSource<Object> earthquakeSource;

    @Mock
    EventRepository eventRepository;

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2024-06-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void savesNewEventsAndSkipsDuplicatesWithoutFailingTheRestOfTheBatch() {
        Event duplicate = new Event("usgs", "us0001", "earthquake", Map.of(), Instant.now());
        Event fresh = new Event("usgs", "us0002", "earthquake", Map.of(), Instant.now());

        given(earthquakeSource.category()).willReturn("earthquake");
        given(earthquakeSource.fetchNormalizedEvents(any())).willReturn(List.of(duplicate, fresh));
        given(eventRepository.save(duplicate)).willThrow(new DataIntegrityViolationException("duplicate key"));
        given(eventRepository.save(fresh)).willReturn(fresh);

        EventPoller poller = new EventPoller(List.<EventSource<?>>of(earthquakeSource), eventRepository, FIXED_CLOCK);

        poller.pollAll(); // must not throw despite the duplicate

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

        EventPoller poller = new EventPoller(
                List.<EventSource<?>>of(failingSource, earthquakeSource), eventRepository, FIXED_CLOCK);

        poller.pollAll(); // must not throw despite the failing source

        verify(eventRepository).save(fresh);
    }
}
