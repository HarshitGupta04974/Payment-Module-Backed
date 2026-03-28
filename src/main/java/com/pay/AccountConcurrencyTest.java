//package com.pay;
//
//import com.pay.application.AccountCommandHandler;
//import com.pay.infrastructure.entity.AccountView;
//import com.pay.infrastructure.respository.AccountViewRepository;
//import org.junit.jupiter.api.Test;
//import org.springframework.beans.factory.annotation.Autowired;
//import org.springframework.boot.test.context.SpringBootTest;
//
//import java.time.Duration;
//import java.util.UUID;
//import java.util.concurrent.*;
//import java.util.concurrent.atomic.AtomicInteger;
//
//import static org.awaitility.Awaitility.await;
//import static org.junit.jupiter.api.Assertions.assertEquals;
//import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
//@SpringBootTest
//public class AccountConcurrencyTest {
//
//    @Autowired
//    private AccountCommandHandler commandHandler;
//
//    @Autowired
//    private AccountViewRepository viewRepository;
//
//    // FIX: Using epsilon for double comparison instead of ==
//    // Floating point arithmetic can produce tiny precision errors like
//    // 900.0000000001 instead of 900.0, which would cause == to fail
//    private static final double BALANCE_DELTA = 0.001;
//    @Autowired
//    private KafkaListenerEndpointRegistry kafkaListenerRegistry;
//    @Test
//    public void testConcurrentWithdrawals() throws InterruptedException {
//
//        await()
//                .alias("Wait for Kafka consumer to be assigned partitions")
//                .atMost(Duration.ofSeconds(30))
//                .pollInterval(Duration.ofMillis(500))
//                .until(() -> kafkaListenerRegistry
//                        .getListenerContainers()
//                        .stream()
//                        .allMatch(c -> c.getAssignedPartitions() != null
//                                && !c.getAssignedPartitions().isEmpty())
//                );
//
//        System.out.println(">>> Kafka consumer ready, partitions assigned");
//        System.out.println(">>> Starting Concurrency Test...");
//
//        // 1. Setup
//        UUID commandId = UUID.randomUUID();
//        String owner = "User_" + UUID.randomUUID().toString().substring(0, 5);
//        double initialBalance = 1000.0;
//
//        // 2. Open account
//        commandHandler.handleOpenAccount(commandId, owner, initialBalance);
//
//        // 3. Wait for projection (READ MODEL READY)
//        AccountView account = await()
//                .alias("Wait for Account Creation Projection")
//                .atMost(Duration.ofSeconds(15))
//                .pollInterval(Duration.ofMillis(300))
//                .until(() ->
//                                viewRepository.findAll().stream()
//                                        .filter(v -> v.getOwnerName().equals(owner))
//                                        .findFirst()
//                                        .orElse(null),
//                        acc -> acc != null
//                );
//
//        UUID accountId = account.getId();
//        System.out.println(">>> Account ready: " + accountId);
//
//        // 4. Concurrency setup
//        int threadCount = 10;
//        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
//        CountDownLatch startLatch = new CountDownLatch(1);
//        CountDownLatch finishLatch = new CountDownLatch(threadCount);
//
//        AtomicInteger successCount = new AtomicInteger(0);
//        AtomicInteger failureCount = new AtomicInteger(0);
//
//        // 5. Fire concurrent withdrawals
//        for (int i = 0; i < threadCount; i++) {
//            executor.submit(() -> {
//                try {
//                    startLatch.await();
//                    commandHandler.handleWithdrawal(UUID.randomUUID(), accountId, 10.0);
//                    successCount.incrementAndGet();
//                } catch (Exception e) {
//                    System.out.println(">>> Withdrawal failed (expected under concurrency): " + e.getMessage());
//                    failureCount.incrementAndGet();
//                } finally {
//                    finishLatch.countDown();
//                }
//            });
//        }
//
//        // 6. Start race — all threads unblock simultaneously
//        startLatch.countDown();
//
//        // 7. Wait for all commands to finish
//        finishLatch.await(10, TimeUnit.SECONDS);
//
//        System.out.println(">>> Commands completed");
//        System.out.println(">>> Success: " + successCount.get());
//        System.out.println(">>> Failures: " + failureCount.get());
//
//        // 8. Compute expected balance based on how many withdrawals actually succeeded
//        // We use successCount (not threadCount) because some may have failed after
//        // exhausting retries on a concurrency conflict — both outcomes are valid
//        double expectedBalance = initialBalance - (successCount.get() * 10.0);
//        System.out.println(">>> Expected final balance: " + expectedBalance);
//
//        // 9. Wait for projection to catch up
//        // FIX: Use Math.abs + epsilon instead of == for double comparison
//        // == on doubles can fail due to floating point precision errors
//        AccountView finalAccount = await()
//                .alias("Wait for Final Balance Projection")
//                .atMost(Duration.ofSeconds(20))
//                .pollInterval(Duration.ofMillis(300))
//                .until(() ->
//                                viewRepository.findById(accountId).orElse(null),
//                        acc -> acc != null && Math.abs(acc.getBalance() - expectedBalance) < BALANCE_DELTA
//                );
//
//        // 10. Final assertion
//        // FIX: Third argument is the allowed delta, not the failure message
//        // Old: assertEquals(expected, actual, "message") — this is the wrong overload for doubles
//        // New: assertEquals(expected, actual, delta) — correct overload for floating point
//        assertEquals(expectedBalance, finalAccount.getBalance(), BALANCE_DELTA);
//
//        System.out.println(">>> ✅ Test Passed. Final Balance: " + finalAccount.getBalance());
//
//        executor.shutdown();
//    }
//}