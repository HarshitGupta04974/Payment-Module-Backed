package com.pay.api;

import com.pay.application.AccountCommandHandler;
import com.pay.infrastructure.entity.AccountView;
import com.pay.infrastructure.respository.AccountViewRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
 * A dedicated controller to bridge the React Dashboard and the Concurrency Logic.
 * This implementation is based on the working AccountConcurrencyTest logic.
 */
@RestController
@RequestMapping("/api/test")
@RequiredArgsConstructor
@Slf4j
public class TestController {

    private final AccountCommandHandler commandHandler;
    private final AccountViewRepository viewRepository;

    /**
     * Triggers a multi-threaded stress test on a specific account.
     * This mirrors the logic found in AccountConcurrencyTest.java.
     */
    @PostMapping("/run-concurrency")
    public Map<String, Object> runStressTest(
            @RequestParam UUID accountId,
            @RequestParam int threads) throws InterruptedException {

        log.info(">>> Dashboard triggered stress test for Account: {} with {} threads", accountId, threads);

        // 1. Verify account exists in Read Model first
        AccountView account = viewRepository.findById(accountId)
                .orElseThrow(() -> new RuntimeException("Account not found in Read Model"));

        // 2. Setup synchronization primitives
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch finishLatch = new CountDownLatch(threads);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        // 3. Prepare the threads
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await(); // Wait for the starting gun
                    // Every thread gets a unique commandId to test Concurrency Control (Version Conflicts)
                    commandHandler.handleWithdrawal(UUID.randomUUID(), accountId, 10.0);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    log.warn(">>> Concurrent withdrawal failed: {}", e.getMessage());
                    failureCount.incrementAndGet();
                } finally {
                    finishLatch.countDown();
                }
            });
        }

        // 4. Start the race!
        long startTime = System.currentTimeMillis();
        startLatch.countDown();

        // 5. Wait for all commands to finish (max 10 seconds)
        boolean completed = finishLatch.await(10, TimeUnit.SECONDS);
        long duration = System.currentTimeMillis() - startTime;

        executor.shutdown();

        // 6. Return results to the React Dashboard
        Map<String, Object> result = new HashMap<>();
        result.put("successful", successCount.get());
        result.put("failed", failureCount.get());
        result.put("durationMs", duration);
        result.put("completed", completed);
        result.put("initialBalance", account.getBalance());

        log.info(">>> Stress test completed in {}ms. Success: {}, Failed: {}",
                duration, successCount.get(), failureCount.get());

        return result;
    }
    /**
     * Simple health check endpoint to verify the Test controller is up and responding.
     */
    @GetMapping("/test/health")
    public  ResponseEntity<Map<String, String>> healthCheck() {
        Map<String, String> status = new HashMap<>();
        status.put("status", "UP");
        status.put("service", "Concurrency Test Service");
        return ResponseEntity.ok(status);
    }
}
