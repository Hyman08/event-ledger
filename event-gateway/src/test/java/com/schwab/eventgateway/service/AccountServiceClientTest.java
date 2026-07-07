package com.schwab.eventgateway.service;

import com.schwab.eventgateway.model.AccountTransactionRequest;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

class AccountServiceClientTest {

    private WireMockServer wireMockServer;
    private AccountServiceClient client;

    @BeforeEach
    void setUp() {
        wireMockServer = new WireMockServer(options().dynamicPort());
        wireMockServer.start();
        WireMock.configureFor("localhost", wireMockServer.port());

        client = new AccountServiceClient("http://localhost:" + wireMockServer.port());
    }

    @AfterEach
    void tearDown() {
        wireMockServer.stop();
    }

    @Test
    void shouldPostTransactionSuccessfully() {
        wireMockServer.stubFor(post(urlPathMatching("/accounts/acct-123/transactions"))
                .willReturn(aResponse()
                        .withStatus(201)));

        client.postTransaction("acct-123", "evt-001", "CREDIT",
                BigDecimal.valueOf(150), "USD",
                Instant.parse("2026-05-15T14:02:11Z"), null);

        wireMockServer.verify(postRequestedFor(urlPathEqualTo("/accounts/acct-123/transactions")));
    }

    @Test
    void shouldHandleAccountServiceError() {
        wireMockServer.stubFor(post(urlPathMatching("/accounts/acct-123/transactions"))
                .willReturn(aResponse()
                        .withStatus(503)));

        org.junit.jupiter.api.Assertions.assertThrows(
                Exception.class,
                () -> client.postTransaction("acct-123", "evt-001", "CREDIT",
                        BigDecimal.valueOf(150), "USD",
                        Instant.parse("2026-05-15T14:02:11Z"), null)
        );
    }
}
