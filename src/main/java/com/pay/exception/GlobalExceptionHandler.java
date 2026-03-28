package com.pay.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Centralized error handling for the entire module.
 * This catches technical database conflicts and functional business errors.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handles MySQL Unique Constraint violations.
     * This occurs when two people try to save the same 'version' for an account simultaneously,
     * or when a duplicate commandId is processed.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleConcurrencyConflict(DataIntegrityViolationException ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now());
        body.put("error", "Conflict");
        body.put("message", "This transaction could not be completed because the account was modified by another user or the request is a duplicate.");
        body.put("details", "Optimistic concurrency control triggered via MySQL unique constraint.");

        return new ResponseEntity<>(body, HttpStatus.CONFLICT);
    }

    /**
     * Handles Business Logic exceptions (e.g., Insufficient Funds).
     * These are thrown by the AccountAggregate during rule validation.
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Object> handleBusinessRules(RuntimeException ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now());
        body.put("error", "Bad Request");
        body.put("message", ex.getMessage());

        return new ResponseEntity<>(body, HttpStatus.BAD_REQUEST);
    }

    /**
     * Fallback for any other unhandled internal server errors.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleGeneralError(Exception ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now());
        body.put("error", "Internal Server Error");
        body.put("message", "An unexpected error occurred. Please contact support.");

        return new ResponseEntity<>(body, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
