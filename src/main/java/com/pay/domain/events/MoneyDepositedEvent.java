package com.pay.domain.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Represents the fact that money was added to the account.
 * Using a Java Record ensures the event is immutable.
 */
public record MoneyDepositedEvent(
        UUID aggregateId,
        double amount,
        Instant occurredAt
) implements DomainEvent {

    // Primary constructor for new deposits
    public MoneyDepositedEvent(UUID aggregateId, double amount) {
        this(aggregateId, amount, Instant.now());
    }

    @Override
    public UUID getAggregateId() {
        return aggregateId;
    }

    @Override
    public Instant getOccurredAt() {
        return occurredAt;
    }
}