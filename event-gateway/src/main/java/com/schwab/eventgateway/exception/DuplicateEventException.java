package com.schwab.eventgateway.exception;

import com.schwab.eventgateway.model.Event;

public class DuplicateEventException extends RuntimeException {

    private final String eventId;
    private final Event existingEvent;

    public DuplicateEventException(String eventId, Event existingEvent) {
        super("Duplicate event: " + eventId);
        this.eventId = eventId;
        this.existingEvent = existingEvent;
    }

    public String getEventId() { return eventId; }

    public Event getExistingEvent() { return existingEvent; }
}
