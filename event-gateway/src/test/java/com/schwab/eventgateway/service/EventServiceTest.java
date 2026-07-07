package com.schwab.eventgateway.service;

import com.schwab.eventgateway.exception.AccountServiceUnavailableException;
import com.schwab.eventgateway.exception.DuplicateEventException;
import com.schwab.eventgateway.model.Event;
import com.schwab.eventgateway.model.EventRequest;
import com.schwab.eventgateway.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;

    @Mock
    private AccountServiceClient accountServiceClient;

    private EventService eventService;

    @BeforeEach
    void setUp() {
        eventService = new EventService(eventRepository, accountServiceClient);
    }

    @Test
    void shouldCreateEventSuccessfully() {
        EventRequest request = createValidRequest();

        when(eventRepository.findById("evt-001")).thenReturn(Optional.empty());
        when(eventRepository.save(any(Event.class))).thenAnswer(i -> i.getArgument(0));

        Event event = eventService.createEvent(request);

        assertNotNull(event);
        assertEquals("evt-001", event.getEventId());
        assertEquals("acct-123", event.getAccountId());
        verify(accountServiceClient).postTransaction(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldRejectDuplicateEvent() {
        EventRequest request = createValidRequest();
        Event existing = new Event("evt-001", "acct-123", "CREDIT", BigDecimal.valueOf(100),
                "USD", Instant.now(), null, Instant.now());

        when(eventRepository.findById("evt-001")).thenReturn(Optional.of(existing));

        assertThrows(DuplicateEventException.class, () -> eventService.createEvent(request));
        verify(eventRepository, never()).save(any());
        verify(accountServiceClient, never()).postTransaction(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldRejectInvalidEventType() {
        EventRequest request = createValidRequest();
        request.setType("INVALID");

        assertThrows(IllegalArgumentException.class, () -> eventService.createEvent(request));
    }

    @Test
    void shouldReturnEventsOrderedByTimestamp() {
        String accountId = "acct-123";
        Event e1 = new Event("evt-002", accountId, "CREDIT", BigDecimal.valueOf(100),
                "USD", Instant.parse("2026-05-15T10:00:00Z"), null, Instant.now());
        Event e2 = new Event("evt-001", accountId, "DEBIT", BigDecimal.valueOf(50),
                "USD", Instant.parse("2026-05-14T10:00:00Z"), null, Instant.now());

        when(eventRepository.findByAccountIdOrderByEventTimestampAsc(accountId))
                .thenReturn(List.of(e2, e1));

        List<Event> events = eventService.getEventsByAccount(accountId);

        assertEquals(2, events.size());
        assertEquals("evt-001", events.get(0).getEventId());
        assertEquals("evt-002", events.get(1).getEventId());
    }

    @Test
    void shouldHandleAccountServiceUnavailable() {
        EventRequest request = createValidRequest();

        when(eventRepository.findById("evt-001")).thenReturn(Optional.empty());
        when(eventRepository.save(any(Event.class))).thenAnswer(i -> i.getArgument(0));
        doThrow(new RuntimeException("Connection refused"))
                .when(accountServiceClient).postTransaction(any(), any(), any(), any(), any(), any(), any());

        assertThrows(AccountServiceUnavailableException.class, () -> eventService.createEvent(request));
    }

    private EventRequest createValidRequest() {
        EventRequest request = new EventRequest();
        request.setEventId("evt-001");
        request.setAccountId("acct-123");
        request.setType("CREDIT");
        request.setAmount(BigDecimal.valueOf(150.00));
        request.setCurrency("USD");
        request.setEventTimestamp(Instant.parse("2026-05-15T14:02:11Z"));
        request.setMetadata("{\"source\":\"mainframe-batch\"}");
        return request;
    }
}
