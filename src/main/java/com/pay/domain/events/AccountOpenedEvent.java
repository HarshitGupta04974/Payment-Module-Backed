package com.pay.domain.events;



import lombok.Data;

import java.time.Instant;
import java.util.UUID;

public record AccountOpenedEvent(
        UUID aggregateId,
        String owner,
        double initialBalance,
        Instant occurredAt
) implements DomainEvent {
    // Convenience constructor
    public AccountOpenedEvent(UUID aggregateId, String owner, double initialBalance) {
        this(aggregateId, owner, initialBalance, Instant.now());
    }

    @Override public UUID getAggregateId() { return aggregateId; }
    @Override public Instant getOccurredAt() { return occurredAt; }
}
