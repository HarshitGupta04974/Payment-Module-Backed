package com.pay.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.UUID;

/**
 * Data sent by the client to open a new account.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OpenAccountRequest {

    // The Unique ID for this specific request to prevent double-processing
    private UUID commandId;

    private String ownerName;

    private double initialDeposit;
}
