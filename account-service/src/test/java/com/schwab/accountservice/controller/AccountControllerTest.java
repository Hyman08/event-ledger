package com.schwab.accountservice.controller;

import com.schwab.accountservice.exception.DuplicateEventException;
import com.schwab.accountservice.model.*;
import com.schwab.accountservice.service.AccountService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountControllerTest {

    @Mock
    private AccountService accountService;

    @InjectMocks
    private AccountController accountController;

    @Test
    void shouldReturn201OnPostTransaction() {
        TransactionRequest request = new TransactionRequest();
        when(accountService.postTransaction(eq("acct-123"), any())).thenReturn(new Transaction());

        ResponseEntity<?> response = accountController.postTransaction("acct-123", request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
    }

    @Test
    void shouldReturn409OnDuplicateTransaction() {
        TransactionRequest request = new TransactionRequest();
        when(accountService.postTransaction(eq("acct-123"), any()))
                .thenThrow(new DuplicateEventException("evt-001"));

        ResponseEntity<?> response = accountController.postTransaction("acct-123", request);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    }

    @Test
    void shouldReturnBalance() {
        BalanceResponse balance = new BalanceResponse("acct-123", BigDecimal.valueOf(500), "USD");
        when(accountService.getBalance("acct-123")).thenReturn(balance);

        ResponseEntity<?> response = accountController.getBalance("acct-123");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertInstanceOf(BalanceResponse.class, response.getBody());
    }

    @Test
    void shouldReturn404ForUnknownAccountBalance() {
        when(accountService.getBalance("unknown")).thenThrow(new IllegalArgumentException("Not found"));

        ResponseEntity<?> response = accountController.getBalance("unknown");

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void shouldReturnAccountDetails() {
        when(accountService.getAccountDetails("acct-123")).thenReturn(new AccountResponse());

        ResponseEntity<?> response = accountController.getAccountDetails("acct-123");

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }
}
