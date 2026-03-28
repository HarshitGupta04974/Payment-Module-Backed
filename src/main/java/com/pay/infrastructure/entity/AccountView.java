package com.pay.infrastructure.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

/**
 * The 'Read Side' (Projection).
 * This table is updated by the Kafka listener to provide fast balance lookups.
 */
@Entity
@Table(name = "account_balances")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccountView {

    @Id
    private UUID id;

    private String ownerName;

    private double balance;

    private Instant lastUpdated;

    // Helps ensure we don't process an older Kafka message over a newer state
    private long lastEventVersion;
}
