package com.schwab.eventgateway.service;

import com.schwab.eventgateway.exception.DuplicateEventException;
import com.schwab.eventgateway.model.Event;
import com.schwab.eventgateway.model.EventRequest;
import com.schwab.eventgateway.repository.EventRepository;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class EventService {

    private static final Logger log = LoggerFactory.getLogger(EventService.class);

    private final EventRepository eventRepository;
    private final AccountServiceClient accountServiceClient;

    public EventService(EventRepository eventRepository, AccountServiceClient accountServiceClient) {
        this.eventRepository = eventRepository;
        this.accountServiceClient = accountServiceClient;
    }

    @Transactional
    @CircuitBreaker(name = "accountService", fallbackMethod = "createEventFallback")
    public Event createEvent(EventRequest request) {
        validateEventType(request.getType());

        Optional<Event> existing = eventRepository.findById(request.getEventId());
        if (existing.isPresent()) {
            log.warn("Duplicate event detected: eventId={}", request.getEventId());
            throw new DuplicateEventException(request.getEventId(), existing.get());
        }

        String metadataJson = request.getMetadata();
        Instant now = Instant.now();

        Event event = new Event(
                request.getEventId(),
                request.getAccountId(),
                request.getType(),
                request.getAmount(),
                request.getCurrency(),
                request.getEventTimestamp(),
                metadataJson,
                now
        );

        eventRepository.save(event);

        accountServiceClient.postTransaction(
                request.getAccountId(),
                request.getEventId(),
                request.getType(),
                request.getAmount(),
                request.getCurrency(),
                request.getEventTimestamp(),
                metadataJson
        );

        log.info("Event created successfully: eventId={}, accountId={}, type={}, amount={}",
                event.getEventId(), event.getAccountId(), event.getType(), event.getAmount());

        return event;
    }

    public Event createEventFallback(EventRequest request, Throwable t) {
        log.error("Circuit breaker or Account Service failure for eventId={}: {}", request.getEventId(), t.getMessage());
        Optional<Event> existing = eventRepository.findById(request.getEventId());
        if (existing.isPresent()) {
            throw new DuplicateEventException(request.getEventId(), existing.get());
        }
        throw new com.schwab.eventgateway.exception.AccountServiceUnavailableException(
                "Account Service is currently unavailable. Please try again later.");
    }

    public Optional<Event> getEvent(String eventId) {
        return eventRepository.findById(eventId);
    }

    public List<Event> getEventsByAccount(String accountId) {
        return eventRepository.findByAccountIdOrderByEventTimestampAsc(accountId);
    }

    private void validateEventType(String type) {
        if (!"CREDIT".equals(type) && !"DEBIT".equals(type)) {
            throw new IllegalArgumentException("Invalid event type: " + type + ". Must be CREDIT or DEBIT.");
        }
    }
}
