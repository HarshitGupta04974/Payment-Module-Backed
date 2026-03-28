package com.pay.infrastructure.kafa;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pay.domain.events.DomainEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@Slf4j
@RequiredArgsConstructor
public class KafkaProducerService {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    private static final String TOPIC = "account-events";

    /**
     * Sends a domain event to Kafka SYNCHRONOUSLY.
     *
     * FIX 1: Replaced fire-and-forget `whenComplete` with a blocking `.get(5, TimeUnit.SECONDS)`.
     *
     * WHY: The old `future.whenComplete(...)` returned immediately without waiting for
     * the Kafka broker to acknowledge the message. This caused a race condition where:
     *   - persistAndPublish() returned to the @Transactional method
     *   - The test started polling Awaitility for the projection
     *   - Kafka hadn't actually received the event yet → consumer saw nothing → test timed out
     *
     * With `.get()`, this method BLOCKS until the broker confirms receipt (or throws after 5s).
     * This ensures that by the time handleOpenAccount() / handleWithdrawal() returns, Kafka
     * definitely has the event and the consumer can process it.
     *
     * FIX 2: The RuntimeException propagation ensures that if Kafka fails, the
     * @Transactional in AccountCommandHandler rolls back the MySQL write too.
     * Without this, MySQL would commit but Kafka wouldn't have the event → split brain.
     */
    public void sendEvent(DomainEvent event) {
        try {
            String key = event.getAggregateId().toString();

            // Inject eventType metadata into the payload for consumer routing
            ObjectNode node = objectMapper.valueToTree(event);
            node.put("eventType", event.getClass().getSimpleName());
            String json = objectMapper.writeValueAsString(node);

            // BLOCKING send — waits up to 5 seconds for broker ACK
            var result = kafkaTemplate.send(TOPIC, key, json).get(5, TimeUnit.SECONDS);

            log.info(">>> Successfully produced event to Kafka [Topic: {}, Partition: {}, Offset: {}]",
                    TOPIC,
                    result.getRecordMetadata().partition(),
                    result.getRecordMetadata().offset());

        } catch (Exception e) {
            log.error("!!! Critical failure producing event to Kafka for aggregate [{}]: {}",
                    event.getAggregateId(), e.getMessage(), e);
            // Propagate so @Transactional in AccountCommandHandler rolls back MySQL too
            throw new RuntimeException("Kafka send failed — transaction will be rolled back", e);
        }
    }
}