package com.schwab.eventgateway.service;

import com.schwab.eventgateway.model.AccountTransactionRequest;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;

@Component
public class AccountServiceClient {

    private static final Logger log = LoggerFactory.getLogger(AccountServiceClient.class);

    private final RestClient restClient;

    public AccountServiceClient(@Value("${account.service.url}") String accountServiceUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(accountServiceUrl)
                .build();
    }

    @CircuitBreaker(name = "accountService")
    public void postTransaction(String accountId, String eventId, String type,
                                BigDecimal amount, String currency,
                                Instant eventTimestamp, String metadata) {
        AccountTransactionRequest request = new AccountTransactionRequest(
                eventId, type, amount, currency, eventTimestamp, metadata
        );

        String traceId = MDC.get("trace_id");

        log.debug("Calling Account Service: accountId={}, eventId={}, traceId={}",
                accountId, eventId, traceId);

        ResponseEntity<Void> response = restClient.post()
                .uri("/accounts/{accountId}/transactions", accountId)
                .header("trace_id", traceId != null ? traceId : "")
                .body(request)
                .retrieve()
                .toBodilessEntity();

        log.debug("Account Service responded: accountId={}, eventId={}, status={}",
                accountId, eventId, response.getStatusCode());
    }
}
