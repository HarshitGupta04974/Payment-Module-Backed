package com.pay.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.UUID;

/**
 * Data sent by the client for Deposits or Withdrawals.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionRequest {

    // Every transaction must have a unique commandId from the frontend
    private UUID commandId;

    private double amount;
}