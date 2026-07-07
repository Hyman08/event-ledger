package com.schwab.eventgateway.controller;

import com.schwab.eventgateway.exception.AccountServiceUnavailableException;
import com.schwab.eventgateway.exception.DuplicateEventException;
import com.schwab.eventgateway.model.Event;
import com.schwab.eventgateway.model.EventRequest;
import com.schwab.eventgateway.model.EventResponse;
import com.schwab.eventgateway.service.EventService;

import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/events")
public class EventController {

    private static final Logger log = LoggerFactory.getLogger(EventController.class);

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @PostMapping
    public ResponseEntity<?> createEvent(@Valid @RequestBody EventRequest request) {
        try {
            Event event = eventService.createEvent(request);
            log.info("Event created: eventId={}", event.getEventId());
            return ResponseEntity.status(HttpStatus.CREATED).body(EventResponse.from(event));
        } catch (DuplicateEventException e) {
            log.warn("Duplicate event rejected: eventId={}", request.getEventId());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(EventResponse.from(e.getExistingEvent()));
        } catch (AccountServiceUnavailableException e) {
            log.error("Account Service unavailable for eventId={}", request.getEventId());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new ErrorResponse("Account Service Unavailable", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(new ErrorResponse("Validation Error", e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getEvent(@PathVariable("id") String eventId) {
        return eventService.getEvent(eventId)
                .map(event -> ResponseEntity.ok(EventResponse.from(event)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<List<EventResponse>> getEventsByAccount(
            @RequestParam("account") String accountId) {
        List<Event> events = eventService.getEventsByAccount(accountId);
        List<EventResponse> responses = events.stream()
                .map(EventResponse::from)
                .toList();
        return ResponseEntity.ok(responses);
    }

    private record ErrorResponse(String error, String message) {}
}
