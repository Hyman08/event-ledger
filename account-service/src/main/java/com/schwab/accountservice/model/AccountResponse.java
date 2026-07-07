package com.schwab.accountservice.model;

import java.math.BigDecimal;
import java.util.List;

public class AccountResponse {

    private String accountId;
    private BigDecimal balance;
    private String currency;
    private List<TransactionSummary> recentTransactions;

    public String getAccountId() { return accountId; }
    public void setAccountId(String accountId) { this.accountId = accountId; }

    public BigDecimal getBalance() { return balance; }
    public void setBalance(BigDecimal balance) { this.balance = balance; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public List<TransactionSummary> getRecentTransactions() { return recentTransactions; }
    public void setRecentTransactions(List<TransactionSummary> recentTransactions) { this.recentTransactions = recentTransactions; }

    public record TransactionSummary(String eventId, String type, BigDecimal amount, java.time.Instant eventTimestamp) {}
}
