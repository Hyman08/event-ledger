package com.schwab.accountservice.exception;

public class DuplicateEventException extends RuntimeException {

    private final String eventId;

    public DuplicateEventException(String eventId) {
        super("Duplicate event: " + eventId);
        this.eventId = eventId;
    }

    public String getEventId() { return eventId; }
}
