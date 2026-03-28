package com.pay.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.domain.events.AccountOpenedEvent;
import com.pay.domain.events.DomainEvent;
import com.pay.domain.events.MoneyDepositedEvent;
import com.pay.domain.events.MoneyWithdrawnEvent;
import com.pay.infrastructure.entity.AccountView;
import com.pay.infrastructure.respository.AccountViewRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * The 'Read Side' Projector.
 * Listens to Kafka and updates the flattened MySQL table for fast queries.
 *
 * KEY FIX: Replaced the SpEL random groupId with a stable group ID.
 *
 * WHY THE RANDOM GROUP ID WAS BROKEN:
 *   - Every app restart created a brand-new consumer group (e.g. test-group-57c5fad3-...)
 *   - A new group must go through: coordinator discovery → join group → partition assignment
 *   - This takes ~300–800ms minimum
 *   - In tests, the command handler produces an event at t=0ms
 *   - The consumer only finishes joining the group at t=400ms
 *   - auto-offset-reset=earliest does NOT help here — it only applies when the consumer
 *     first reads a partition, but if the event arrived before partition assignment
 *     completed, the first poll may return 0 records depending on internal fetch timing
 *   - Result: "Received: 0 records" → projection never updates → Awaitility timeout
 *
 * WHY A STABLE GROUP ID FIXES IT:
 *   - The group "account-projection-group" is established at application startup
 *   - By the time any test calls handleOpenAccount(), the consumer is already assigned
 *     partitions and actively polling
 *   - Events produced after startup are delivered on the very next poll cycle (~100ms)
 *
 * FOR TEST ISOLATION:
 *   - If you need each test to read from offset 0, use @DirtiesContext(classMode = AFTER_EACH_TEST_METHOD)
 *     on your test class, or reset offsets programmatically using AdminClient before each test.
 *   - Do NOT use random group IDs — they trade test isolation for a worse race condition.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AccountProjectionHandler {

    private final AccountViewRepository repository;
    private final ObjectMapper objectMapper;

    /**
     * FIX: Stable group ID — consumer is ready before any test fires.
     * Removed the SpEL #{T(java.util.UUID).randomUUID().toString()} expression.
     */
    @KafkaListener(
            topics = "account-events",
            groupId = "account-projection-group",
            containerFactory = "kafkaListenerContainerFactory"
    )
    @Transactional
    public void onEvent(String message) {
        try {
            log.info(">>> Received raw event from Kafka: {}", message);

            DomainEvent event = mapToEvent(message);
            if (event == null) {
                log.warn(">>> Skipping: event mapping returned null for message: {}", message);
                return;
            }

            log.info(">>> Projecting event type: {}", event.getClass().getSimpleName());

            if (event instanceof AccountOpenedEvent e) {
                handleAccountOpened(e);
            } else if (event instanceof MoneyDepositedEvent e) {
                handleMoneyDeposited(e);
            } else if (event instanceof MoneyWithdrawnEvent e) {
                handleMoneyWithdrawn(e);
            } else {
                log.warn(">>> No handler for event type: {}", event.getClass().getSimpleName());
            }

        } catch (Exception e) {
            log.error("!!! Critical error processing Kafka event: {}", message, e);
        }
    }

    // -------------------------------------------------------------------------
    // Event mapping
    // -------------------------------------------------------------------------

    private DomainEvent mapToEvent(String json) throws Exception {
        JsonNode node = objectMapper.readTree(json);

        JsonNode typeNode = node.get("eventType");
        if (typeNode == null || typeNode.isNull()) {
            log.error("!!! Invalid JSON: 'eventType' field missing. Content: {}", json);
            return null;
        }

        String eventType = typeNode.asText().trim();
        log.info(">>> Mapping event type: '{}'", eventType);

        return switch (eventType) {
            case "AccountOpenedEvent"  -> objectMapper.readValue(json, AccountOpenedEvent.class);
            case "MoneyDepositedEvent" -> objectMapper.readValue(json, MoneyDepositedEvent.class);
            case "MoneyWithdrawnEvent" -> objectMapper.readValue(json, MoneyWithdrawnEvent.class);
            default -> {
                log.error("!!! Unknown event type: '{}'", eventType);
                yield null;
            }
        };
    }

    // -------------------------------------------------------------------------
    // Projection handlers
    // -------------------------------------------------------------------------

    private void handleAccountOpened(AccountOpenedEvent event) {
        log.info(">>> Handling AccountOpened for ID: {}", event.aggregateId());

        AccountView view = AccountView.builder()
                .id(event.aggregateId())
                .ownerName(event.owner())
                .balance(event.initialBalance())
                .lastUpdated(Instant.now())
                .lastEventVersion(1)
                .build();

        AccountView saved = repository.save(view);
        log.info(">>> AccountView created. DB ID: {}", saved.getId());
    }

    private void handleMoneyDeposited(MoneyDepositedEvent event) {
        log.info(">>> Handling MoneyDeposited for ID: {} | Amount: {}", event.aggregateId(), event.amount());

        repository.findById(event.aggregateId()).ifPresentOrElse(view -> {
            view.setBalance(view.getBalance() + event.amount());
            view.setLastUpdated(Instant.now());
            view.setLastEventVersion(view.getLastEventVersion() + 1);
            repository.save(view);
            log.info(">>> Balance updated (Deposit). ID: {} | New balance: {}", view.getId(), view.getBalance());
        }, () -> log.error("!!! Deposit projection failed: AccountView not found for ID: {}", event.aggregateId()));
    }

    private void handleMoneyWithdrawn(MoneyWithdrawnEvent event) {
        log.info(">>> Handling MoneyWithdrawn for ID: {} | Amount: {}", event.aggregateId(), event.amount());

        repository.findById(event.aggregateId()).ifPresentOrElse(view -> {
            view.setBalance(view.getBalance() - event.amount());
            view.setLastUpdated(Instant.now());
            view.setLastEventVersion(view.getLastEventVersion() + 1);
            repository.save(view);
            log.info(">>> Balance updated (Withdrawal). ID: {} | New balance: {}", view.getId(), view.getBalance());
        }, () -> log.error("!!! Withdrawal projection failed: AccountView not found for ID: {}", event.aggregateId()));
    }
}