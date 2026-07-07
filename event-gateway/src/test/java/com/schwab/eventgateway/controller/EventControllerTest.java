package com.schwab.eventgateway.controller;

import com.schwab.eventgateway.exception.AccountServiceUnavailableException;
import com.schwab.eventgateway.exception.DuplicateEventException;
import com.schwab.eventgateway.model.Event;
import com.schwab.eventgateway.model.EventRequest;
import com.schwab.eventgateway.model.EventResponse;
import com.schwab.eventgateway.service.EventService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventControllerTest {

    @Mock
    private EventService eventService;

    @InjectMocks
    private EventController eventController;

    @Test
    void shouldReturn201OnCreateEvent() {
        EventRequest request = new EventRequest();
        when(eventService.createEvent(any())).thenReturn(createTestEvent());

        ResponseEntity<?> response = eventController.createEvent(request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertInstanceOf(EventResponse.class, response.getBody());
    }

    @Test
    void shouldReturn409OnDuplicateEvent() {
        EventRequest request = new EventRequest();
        Event existing = createTestEvent();
        when(eventService.createEvent(any())).thenThrow(new DuplicateEventException("evt-001", existing));

        ResponseEntity<?> response = eventController.createEvent(request);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    }

    @Test
    void shouldReturn503WhenAccountServiceDown() {
        EventRequest request = new EventRequest();
        when(eventService.createEvent(any())).thenThrow(
                new AccountServiceUnavailableException("Account Service unavailable"));

        ResponseEntity<?> response = eventController.createEvent(request);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
    }

    @Test
    void shouldReturnEventOnGetById() {
        when(eventService.getEvent("evt-001")).thenReturn(Optional.of(createTestEvent()));

        ResponseEntity<?> response = eventController.getEvent("evt-001");

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void shouldReturn404OnGetByUnknownId() {
        when(eventService.getEvent("unknown")).thenReturn(Optional.empty());

        ResponseEntity<?> response = eventController.getEvent("unknown");

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void shouldReturnEventsByAccount() {
        when(eventService.getEventsByAccount("acct-123")).thenReturn(List.of(createTestEvent()));

        ResponseEntity<List<EventResponse>> response = eventController.getEventsByAccount("acct-123");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(1, response.getBody().size());
    }

    private Event createTestEvent() {
        return new Event("evt-001", "acct-123", "CREDIT", BigDecimal.valueOf(150.00),
                "USD", Instant.parse("2026-05-15T14:02:11Z"), null, Instant.now());
    }
}
