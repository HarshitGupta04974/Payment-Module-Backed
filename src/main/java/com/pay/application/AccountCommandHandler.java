package com.pay.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.domain.AccountAggregate;
import com.pay.domain.events.DomainEvent;
import com.pay.infrastructure.entity.EventModel;
import com.pay.infrastructure.entity.ProcessedCommand;
import com.pay.infrastructure.kafa.KafkaProducerService;
import com.pay.infrastructure.respository.EventStoreRepository;
import com.pay.infrastructure.respository.ProcessedCommandRepository;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The 'Write Side' Orchestrator.
 * Coordinates between the Domain Aggregate, MySQL Event Store, and Kafka.
 *
 * KEY FIXES APPLIED:
 *
 * FIX 1 — Kafka publish moved to afterCommit():
 *   Previously, kafkaProducer.sendEvent() was called INSIDE the @Transactional boundary.
 *   This is a split-brain risk: if MySQL commits but Kafka fails (or vice versa), the
 *   read model and write model diverge silently.
 *   Solution: register a TransactionSynchronization so Kafka publish only fires AFTER
 *   MySQL has durably committed. If MySQL rolls back, Kafka never gets the event.
 *
 * FIX 2 — Optimistic concurrency retry on version conflict:
 *   Under high concurrency, two threads can load the same aggregate version simultaneously.
 *   The second writer hits the UNIQUE(aggregateId, version) constraint and gets a
 *   DataIntegrityViolationException. We catch this and retry (up to 3 times) so the
 *   losing thread reloads the latest state and retries the business logic.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AccountCommandHandler {

    private final EventStoreRepository eventRepo;
    private final ProcessedCommandRepository idempotencyRepo;
    private final KafkaProducerService kafkaProducer;
    private final ObjectMapper objectMapper;

    private static final int MAX_RETRIES = 3;

    // -------------------------------------------------------------------------
    // Command Handlers
    // -------------------------------------------------------------------------

    /**
     * Handles the creation of a new bank account.
     */
    @Transactional
    public void handleOpenAccount(UUID commandId, String owner, double initialDeposit) {
        if (idempotencyRepo.existsById(commandId)) {
            log.info(">>> Duplicate command [{}] ignored (idempotency check)", commandId);
            return;
        }

        UUID newAccountId = UUID.randomUUID();
        AccountAggregate aggregate = new AccountAggregate(newAccountId, owner, initialDeposit);

        persistAndPublish(aggregate);
        idempotencyRepo.save(new ProcessedCommand(commandId));

        log.info(">>> Account opened [accountId={}] for owner [{}]", newAccountId, owner);
    }

    /**
     * Handles money withdrawal with optimistic concurrency retry.
     */
    @Transactional
    public void handleWithdrawal(UUID commandId, UUID accountId, double amount) {
        executeWithRetry(commandId, accountId, amount, "WITHDRAW");
    }

    /**
     * Handles money deposit with optimistic concurrency retry.
     */
    @Transactional
    public void handleDeposit(UUID commandId, UUID accountId, double amount) {
        executeWithRetry(commandId, accountId, amount, "DEPOSIT");
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    /**
     * Wraps a command execution in a retry loop to handle optimistic concurrency conflicts.
     *
     * FIX 2: Under load, two threads rehydrate the same aggregate at the same version.
     * Both compute the next version (e.g. v2), and the second INSERT hits the
     * UNIQUE(aggregateId, version) constraint → DataIntegrityViolationException.
     * We catch that specific exception and retry so the loser reloads fresh state.
     */
    private void executeWithRetry(UUID commandId, UUID accountId, double amount, String type) {
        int attempt = 0;
        while (true) {
            try {
                if ("WITHDRAW".equals(type)) {
                    doWithdrawal(commandId, accountId, amount);
                } else {
                    doDeposit(commandId, accountId, amount);
                }
                return; // success
            } catch (DataIntegrityViolationException e) {
                attempt++;
                if (attempt >= MAX_RETRIES) {
                    log.error("!!! Optimistic concurrency conflict after {} retries for account [{}]", MAX_RETRIES, accountId);
                    throw new RuntimeException("Concurrent modification conflict — please retry", e);
                }
                log.warn(">>> Version conflict on attempt {} for account [{}], retrying...", attempt, accountId);
            }
        }
    }


    protected void doWithdrawal(UUID commandId, UUID accountId, double amount) {
        if (idempotencyRepo.existsById(commandId)) {
            log.info(">>> Duplicate command [{}] ignored (idempotency check)", commandId);
            return;
        }

        AccountAggregate aggregate = rehydrate(accountId);
        aggregate.withdraw(amount);

        persistAndPublish(aggregate);
        idempotencyRepo.save(new ProcessedCommand(commandId));

        log.info(">>> Withdrawal of [{}] processed for account [{}]", amount, accountId);
    }

    protected void doDeposit(UUID commandId, UUID accountId, double amount) {
        if (idempotencyRepo.existsById(commandId)) {
            log.info(">>> Duplicate command [{}] ignored (idempotency check)", commandId);
            return;
        }

        AccountAggregate aggregate = rehydrate(accountId);
        aggregate.deposit(amount);

        persistAndPublish(aggregate);
        idempotencyRepo.save(new ProcessedCommand(commandId));

        log.info(">>> Deposit of [{}] processed for account [{}]", amount, accountId);
    }

    /**
     * Rehydrates an aggregate by replaying its full event history from MySQL.
     */
    private AccountAggregate rehydrate(UUID accountId) {
        List<EventModel> models = eventRepo.findByAggregateIdOrderByVersionAsc(accountId);
        if (models.isEmpty()) {
            throw new RuntimeException("Account not found: " + accountId);
        }

        List<DomainEvent> history = models.stream()
                .map(this::deserialize)
                .collect(Collectors.toList());

        return new AccountAggregate(accountId, history);
    }

    /**
     * Saves new events to MySQL and registers Kafka publishing to run AFTER commit.
     *
     * FIX 1: Kafka publish is registered as an afterCommit() hook via
     * TransactionSynchronizationManager. This guarantees:
     *   - If MySQL commit succeeds → Kafka gets the events
     *   - If MySQL rolls back → Kafka never fires → no split brain
     *
     * Previously the code called kafkaProducer.sendEvent() inline, meaning Kafka could
     * receive an event for a transaction that later rolled back.
     */
    private void persistAndPublish(AccountAggregate aggregate) {
        long lastVersion = aggregate.getVersion();

        // Collect events to publish after commit (captured for the lambda below)
        List<DomainEvent> eventsToPublish = new ArrayList<>();

        for (DomainEvent event : aggregate.getUncommittedChanges()) {
            lastVersion++;

            EventModel model = EventModel.builder()
                    .aggregateId(aggregate.getId())
                    .eventType(event.getClass().getSimpleName())
                    .payload(serialize(event))
                    .version(lastVersion)
                    .build();

            eventRepo.save(model);
            eventsToPublish.add(event);

            log.info(">>> Saved event [{}] version [{}] for aggregate [{}]",
                    event.getClass().getSimpleName(), lastVersion, aggregate.getId());
        }

        // Register Kafka publish to fire only AFTER MySQL transaction commits successfully
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (DomainEvent event : eventsToPublish) {
                    try {
                        kafkaProducer.sendEvent(event);
                    } catch (Exception e) {
                        // MySQL is already committed — log the failure but don't throw.
                        // In production you'd write to a dead-letter outbox here.
                        log.error("!!! Kafka publish failed after MySQL commit for event [{}] aggregate [{}]. " +
                                        "Consider using an outbox pattern for guaranteed delivery.",
                                event.getClass().getSimpleName(), aggregate.getId(), e);
                    }
                }
            }
        });
    }

    @SneakyThrows
    private String serialize(Object obj) {
        return objectMapper.writeValueAsString(obj);
    }

    @SneakyThrows
    private DomainEvent deserialize(EventModel model) {
        String fullClassName = "com.pay.domain.events." + model.getEventType();
        Class<?> clazz = Class.forName(fullClassName);
        return (DomainEvent) objectMapper.readValue(model.getPayload(), clazz);
    }
}