package com.pay.api;

import com.pay.infrastructure.entity.AccountView;
import com.pay.infrastructure.respository.AccountViewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

/**
 * The 'Read Side' Controller.
 * Provides access to the projection table.
 * NOTE: @CrossOrigin is removed because we are using a Vite Proxy.
 */
@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
public class AccountQueryController {

    private final AccountViewRepository repository;

    /**
     * Fetch all accounts for the dashboard list.
     */
    @GetMapping
    public ResponseEntity<List<AccountView>> getAllAccounts() {
        return ResponseEntity.ok(repository.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<AccountView> getAccount(@PathVariable UUID id) {
        return repository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
    @GetMapping("/query/health")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("Query side is healthy");
    }
}