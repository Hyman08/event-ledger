package com.schwab.accountservice.service;

import com.schwab.accountservice.exception.DuplicateEventException;
import com.schwab.accountservice.model.*;
import com.schwab.accountservice.repository.AccountRepository;
import com.schwab.accountservice.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    public AccountService(AccountRepository accountRepository, TransactionRepository transactionRepository) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public Transaction postTransaction(String accountId, TransactionRequest request) {
        if (!"CREDIT".equals(request.getType()) && !"DEBIT".equals(request.getType())) {
            throw new IllegalArgumentException("Invalid transaction type: " + request.getType());
        }

        Optional<Transaction> existing = transactionRepository.findByEventId(request.getEventId());
        if (existing.isPresent()) {
            log.warn("Duplicate transaction rejected: eventId={}", request.getEventId());
            throw new DuplicateEventException(request.getEventId());
        }

        Account account = accountRepository.findById(accountId)
                .orElseGet(() -> {
                    Account newAccount = new Account(accountId, request.getCurrency());
                    log.info("Created new account: accountId={}, currency={}", accountId, request.getCurrency());
                    return accountRepository.save(newAccount);
                });

        BigDecimal delta = "CREDIT".equals(request.getType()) ? request.getAmount() : request.getAmount().negate();
        account.setBalance(account.getBalance().add(delta));
        accountRepository.save(account);

        Transaction transaction = new Transaction(
                request.getEventId(),
                accountId,
                request.getType(),
                request.getAmount(),
                request.getCurrency(),
                request.getEventTimestamp(),
                request.getMetadata(),
                Instant.now()
        );
        Transaction saved = transactionRepository.save(transaction);

        log.info("Transaction applied: eventId={}, accountId={}, type={}, amount={}, balance={}",
                request.getEventId(), accountId, request.getType(), request.getAmount(), account.getBalance());

        return saved;
    }

    public BalanceResponse getBalance(String accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + accountId));
        return new BalanceResponse(account.getAccountId(), account.getBalance(), account.getCurrency());
    }

    public AccountResponse getAccountDetails(String accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + accountId));

        List<Transaction> transactions = transactionRepository
                .findByAccountIdOrderByEventTimestampAsc(accountId);

        List<AccountResponse.TransactionSummary> summaries = transactions.stream()
                .map(tx -> new AccountResponse.TransactionSummary(
                        tx.getEventId(), tx.getType(), tx.getAmount(), tx.getEventTimestamp()))
                .toList();

        AccountResponse response = new AccountResponse();
        response.setAccountId(account.getAccountId());
        response.setBalance(account.getBalance());
        response.setCurrency(account.getCurrency());
        response.setRecentTransactions(summaries);
        return response;
    }
}
