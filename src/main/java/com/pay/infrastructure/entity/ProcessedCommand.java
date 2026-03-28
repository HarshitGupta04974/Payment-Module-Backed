package com.pay.infrastructure.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Prevents 'Double Clicks' or duplicate network requests.
 */
@Entity
@Table(name = "processed_commands")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ProcessedCommand {

    @Id
    private UUID commandId; // The unique ID from the frontend/client header

    private LocalDateTime processedAt;

    public ProcessedCommand(UUID commandId) {
        this.commandId = commandId;
        this.processedAt = LocalDateTime.now();
    }
}