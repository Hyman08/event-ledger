package com.schwab.accountservice.controller;

import com.schwab.accountservice.exception.DuplicateEventException;
import com.schwab.accountservice.model.*;
import com.schwab.accountservice.service.AccountService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/accounts")
public class AccountController {

    private static final Logger log = LoggerFactory.getLogger(AccountController.class);

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping("/{accountId}/transactions")
    public ResponseEntity<?> postTransaction(
            @PathVariable String accountId,
            @Valid @RequestBody TransactionRequest request) {
        try {
            Transaction transaction = accountService.postTransaction(accountId, request);
            log.info("Transaction recorded: eventId={}, accountId={}",
                    transaction.getEventId(), accountId);
            return ResponseEntity.status(HttpStatus.CREATED).body(transaction);
        } catch (DuplicateEventException e) {
            log.warn("Duplicate transaction: eventId={}", e.getEventId());
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Duplicate event", "eventId", e.getEventId()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation Error", "message", e.getMessage()));
        }
    }

    @GetMapping("/{accountId}/balance")
    public ResponseEntity<?> getBalance(@PathVariable String accountId) {
        try {
            BalanceResponse balance = accountService.getBalance(accountId);
            return ResponseEntity.ok(balance);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<?> getAccountDetails(@PathVariable String accountId) {
        try {
            AccountResponse details = accountService.getAccountDetails(accountId);
            return ResponseEntity.ok(details);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
