package com.pay.infrastructure.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

/**
 * The 'Write Side' of the system.
 * This table stores every single change as an immutable event.
 */
@Entity
@Table(name = "events", uniqueConstraints = {
        // CRITICAL: This composite unique key prevents the 'multiple persons' race condition.
        // It ensures that for a specific account, 'Version 5' can only be saved once.
        @UniqueConstraint(columnNames = {"aggregateId", "version"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private UUID aggregateId;

    @Column(nullable = false)
    private String eventType; // e.g., "AccountOpenedEvent", "MoneyWithdrawnEvent"

    @Lob
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String payload; // The event data stored as a JSON string

    @Column(nullable = false)
    private long version; // The sequence number (1, 2, 3...)
    @Builder.Default
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
