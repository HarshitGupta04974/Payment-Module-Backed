package com.pay.domain;

import com.pay.domain.events.*;
import lombok.Getter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
public class AccountAggregate {
    private UUID id;
    private double balance;
    private long version; // Tracks the current sequence in MySQL

    // List of new events generated during a command that haven't been saved yet
    private final List<DomainEvent> uncommittedChanges = new ArrayList<>();

    /**
     * CONSTRUCTOR 1: For creating a brand NEW account.
     */
    public AccountAggregate(UUID id, String owner, double initialDeposit) {
        this.id = id;
        // We raise the first "Fact" of this account's life
        applyNewEvent(new AccountOpenedEvent(id, owner, initialDeposit));
    }

    /**
     * CONSTRUCTOR 2: For "Rehydrating" an existing account from MySQL history.
     */
    public AccountAggregate(UUID id, List<DomainEvent> history) {
        this.id = id;
        // Replay every past event to calculate the current balance
        history.forEach(this::apply);
        // The version is simply the number of events already in the database
        this.version = history.size();
    }

    // --- BUSINESS LOGIC (COMMANDS) ---

    public void withdraw(double amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Withdrawal amount must be positive.");
        }
        if (this.balance < amount) {
            throw new RuntimeException("Insufficient funds! Current balance: " + this.balance);
        }

        // If logic passes, we "record" the intent as a fact
        applyNewEvent(new MoneyWithdrawnEvent(this.id, amount));
    }

    public void deposit(double amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Deposit amount must be positive.");
        }
        applyNewEvent(new MoneyDepositedEvent(this.id, amount));
    }

    // --- STATE CHANGES (EVENTS) ---

    /**
     * This method is the ONLY place where the 'balance' field is actually modified.
     * It is used for both replaying history AND processing new commands.
     */
    private void apply(DomainEvent event) {
        if (event instanceof AccountOpenedEvent e) {
            this.balance = e.initialBalance();
        } else if (event instanceof MoneyDepositedEvent e) {
            this.balance += e.amount();
        } else if (event instanceof MoneyWithdrawnEvent e) {
            this.balance -= e.amount();
        }
    }

    /**
     * Helper to update the local state and queue the event for the Database/Kafka.
     */
    private void applyNewEvent(DomainEvent event) {
        apply(event);
        this.uncommittedChanges.add(event);
    }
}
