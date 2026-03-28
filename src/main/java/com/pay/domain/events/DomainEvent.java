package com.pay.domain.events;

import java.time.Instant;
import java.util.UUID;

public interface DomainEvent {
    UUID getAggregateId();
    Instant getOccurredAt();
}