package com.pay.domain.events;

import java.time.Instant;
import java.util.UUID;

public record MoneyWithdrawnEvent(
        UUID aggregateId,
        double amount,
        Instant occurredAt
) implements DomainEvent {
    public MoneyWithdrawnEvent(UUID aggregateId, double amount) {
        this(aggregateId, amount, Instant.now());
    }

    @Override public UUID getAggregateId() { return aggregateId; }
    @Override public Instant getOccurredAt() { return occurredAt; }
}