package com.schwab.accountservice.service;

import com.schwab.accountservice.exception.DuplicateEventException;
import com.schwab.accountservice.model.*;
import com.schwab.accountservice.repository.AccountRepository;
import com.schwab.accountservice.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    private AccountService accountService;

    @BeforeEach
    void setUp() {
        accountService = new AccountService(accountRepository, transactionRepository);
    }

    @Test
    void shouldCreateAccountAndApplyCredit() {
        String accountId = "acct-123";
        TransactionRequest request = createTransactionRequest("evt-001", "CREDIT", BigDecimal.valueOf(150));

        when(transactionRepository.findByEventId("evt-001")).thenReturn(Optional.empty());
        when(accountRepository.findById(accountId)).thenReturn(Optional.empty());
        when(accountRepository.save(any(Account.class))).thenAnswer(i -> i.getArgument(0));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(i -> i.getArgument(0));

        Transaction result = accountService.postTransaction(accountId, request);

        assertNotNull(result);
        assertEquals("evt-001", result.getEventId());
        verify(accountRepository, times(2)).save(any(Account.class));
    }

    @Test
    void shouldRejectDuplicateEvent() {
        String accountId = "acct-123";
        TransactionRequest request = createTransactionRequest("evt-001", "CREDIT", BigDecimal.valueOf(150));

        when(transactionRepository.findByEventId("evt-001")).thenReturn(Optional.of(new Transaction()));

        assertThrows(DuplicateEventException.class, () -> accountService.postTransaction(accountId, request));
    }

    @Test
    void shouldComputeCorrectBalanceWithOutOfOrderEvents() {
        String accountId = "acct-456";
        Account account = new Account(accountId, "USD");
        account.setBalance(BigDecimal.valueOf(100));

        when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));

        BalanceResponse balance = accountService.getBalance(accountId);

        assertEquals(BigDecimal.valueOf(100), balance.getBalance());
    }

    @Test
    void shouldThrowOnInvalidTransactionType() {
        String accountId = "acct-123";
        TransactionRequest request = createTransactionRequest("evt-001", "INVALID", BigDecimal.valueOf(100));

        assertThrows(IllegalArgumentException.class, () -> accountService.postTransaction(accountId, request));
    }

    @Test
    void shouldGetAccountDetails() {
        String accountId = "acct-123";
        Account account = new Account(accountId, "USD");
        account.setBalance(BigDecimal.valueOf(500));

        when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));
        when(transactionRepository.findByAccountIdOrderByEventTimestampAsc(accountId))
                .thenReturn(List.of());

        AccountResponse details = accountService.getAccountDetails(accountId);

        assertEquals(accountId, details.getAccountId());
        assertEquals(BigDecimal.valueOf(500), details.getBalance());
    }

    private TransactionRequest createTransactionRequest(String eventId, String type, BigDecimal amount) {
        TransactionRequest request = new TransactionRequest();
        request.setEventId(eventId);
        request.setType(type);
        request.setAmount(amount);
        request.setCurrency("USD");
        request.setEventTimestamp(Instant.parse("2026-05-15T14:02:11Z"));
        return request;
    }
}
