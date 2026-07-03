package com.pay.api;

import com.pay.api.dto.OpenAccountRequest;
import com.pay.api.dto.TransactionRequest;
import com.pay.application.AccountCommandHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The 'Write Side' Controller.
 * NOTE: @CrossOrigin is removed because we are using a Vite Proxy.
 */
@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
public class    AccountCommandController {

    private final AccountCommandHandler commandHandler;

    @PostMapping("/open")
    public ResponseEntity<String> openAccount(@RequestBody OpenAccountRequest request) {
        commandHandler.handleOpenAccount(
                request.getCommandId(),
                request.getOwnerName(),
                request.getInitialDeposit()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body("Account opening request accepted.");
    }

    @PostMapping("/{id}/deposit")
    public ResponseEntity<String> deposit(
            @PathVariable UUID id,
            @RequestBody TransactionRequest request) {
        commandHandler.handleDeposit(request.getCommandId(), id, request.getAmount());
        return ResponseEntity.accepted().body("Deposit request accepted.");
    }

    @PostMapping("/{id}/withdraw")
    public ResponseEntity<String> withdraw(
            @PathVariable UUID id,
            @RequestBody TransactionRequest request) {
        commandHandler.handleWithdrawal(request.getCommandId(), id, request.getAmount());
        return ResponseEntity.accepted().body("Withdrawal request accepted.");
    }
    /**
     * Simple health check endpoint to verify the controller is up and responding.
     */
    @GetMapping("/command/health")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("Command side is healthy");
    }
//    @PostMapping("/test/run-concurrency")
//    public ResponseEntity<Map<String, Object>> runStressTest(
//            @RequestParam UUID accountId,
//            @RequestParam int threads) throws InterruptedException {
//
//        ExecutorService executor = Executors.newFixedThreadPool(threads);
//        CountDownLatch startLatch = new CountDownLatch(1);
//        CountDownLatch finishLatch = new CountDownLatch(threads);
//
//        AtomicInteger successCount = new AtomicInteger(0);
//        AtomicInteger failureCount = new AtomicInteger(0);
//
//        for (int i = 0; i < threads; i++) {
//            executor.submit(() -> {
//                try {
//                    startLatch.await();
//                    commandHandler.handleWithdrawal(UUID.randomUUID(), accountId, 10.0);
//                    successCount.incrementAndGet();
//                } catch (Exception e) {
//                    failureCount.incrementAndGet();
//                } finally {
//                    finishLatch.countDown();
//                }
//            });
//        }
//
//        startLatch.countDown();
//        boolean completed = finishLatch.await(15, TimeUnit.SECONDS);
//        executor.shutdown();
//
//        Map<String, Object> response = new HashMap<>();
//        response.put("successful", successCount.get());
//        response.put("failed", failureCount.get());
//        response.put("timedOut", !completed);
//
//        return ResponseEntity.ok(response);
//    }
}