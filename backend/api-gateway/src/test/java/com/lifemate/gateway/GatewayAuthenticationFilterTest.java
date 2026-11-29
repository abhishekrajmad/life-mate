package com.lifemate.gateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayAuthenticationFilterTest {

    private static final String WEBHOOK_TOKEN = "webhook-token-with-at-least-32-characters";

    private GatewaySecurityProperties security;
    private GatewayAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        security = new GatewaySecurityProperties();
        security.setEnabled(true);
        security.setFirebaseProjectId("test-project");
        security.setWebhookToken(WEBHOOK_TOKEN);
        security.setLocalUserId("local-user");
        security.setWebhookUserId("webhook-user");

        ReactiveJwtDecoder decoder = token -> switch (token) {
            case "verified-token" -> Mono.just(firebaseJwt(true));
            case "unverified-token" -> Mono.just(firebaseJwt(false));
            default -> Mono.error(new JwtException("Invalid test token"));
        };
        filter = new GatewayAuthenticationFilter(security, decoder);
    }

    @Test
    void acceptsVerifiedFirebaseTokenAndRemovesItBeforeForwarding() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer verified-token")
                        .header(GatewayHeaders.AUTHENTICATED_USER, "spoofed-user"));
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, forwardedExchange -> {
            forwarded.set(true);
            assertThat(forwardedExchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION)).isNull();
            assertThat(forwardedExchange.getRequest().getHeaders()
                    .getFirst(GatewayHeaders.AUTHENTICATED_USER)).isEqualTo("firebase-user-123");
            return forwardedExchange.getResponse().setComplete();
        }).block();

        assertThat(forwarded).isTrue();
    }

    @Test
    void rejectsMissingBearerTokenWhenAuthenticationIsEnabled() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/dashboard/summary"));
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, forwardedExchange -> {
            forwarded.set(true);
            return forwardedExchange.getResponse().setComplete();
        }).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(forwarded).isFalse();
    }

    @Test
    void rejectsUnverifiedFirebaseEmail() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer unverified-token"));

        filter.filter(exchange, forwardedExchange -> forwardedExchange.getResponse().setComplete()).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsInvalidFirebaseToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"));

        filter.filter(exchange, forwardedExchange -> forwardedExchange.getResponse().setComplete()).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void webhookRequiresItsDedicatedToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post(GatewayAuthenticationFilter.WEBHOOK_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer verified-token"));

        filter.filter(exchange, forwardedExchange -> forwardedExchange.getResponse().setComplete()).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void acceptsWebhookTokenAndRemovesCredentialsBeforeForwarding() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post(GatewayAuthenticationFilter.WEBHOOK_PATH)
                        .header(GatewayAuthenticationFilter.WEBHOOK_TOKEN_HEADER, WEBHOOK_TOKEN)
                        .header(GatewayHeaders.AUTHENTICATED_USER, "spoofed-user"));
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, forwardedExchange -> {
            forwarded.set(true);
            assertThat(forwardedExchange.getRequest().getHeaders()
                    .getFirst(GatewayAuthenticationFilter.WEBHOOK_TOKEN_HEADER)).isNull();
            assertThat(forwardedExchange.getRequest().getHeaders()
                    .getFirst(GatewayHeaders.AUTHENTICATED_USER)).isEqualTo("webhook-user");
            return forwardedExchange.getResponse().setComplete();
        }).block();

        assertThat(forwarded).isTrue();
    }

    @Test
    void allowsCorsPreflightWithoutCredentials() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.method(HttpMethod.OPTIONS, "/api/v1/expenses"));
        AtomicBoolean forwarded = new AtomicBoolean();

        filter.filter(exchange, forwardedExchange -> {
            forwarded.set(true);
            assertThat(forwardedExchange.getRequest().getHeaders()
                    .getFirst(GatewayHeaders.AUTHENTICATED_USER)).isNull();
            return forwardedExchange.getResponse().setComplete();
        }).block();

        assertThat(forwarded).isTrue();
    }

    @Test
    void allowsUnauthenticatedLoopbackDevelopmentUsingLocalIdentity() {
        security.setEnabled(false);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/expenses"));

        filter.filter(exchange, forwardedExchange -> {
            assertThat(forwardedExchange.getRequest().getHeaders()
                    .getFirst(GatewayHeaders.AUTHENTICATED_USER)).isEqualTo("local-user");
            return forwardedExchange.getResponse().setComplete();
        }).block();
    }

    @Test
    void stillValidatesFirebaseTokensWhenLoopbackFallbackIsEnabled() {
        security.setEnabled(false);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer verified-token"));

        filter.filter(exchange, forwardedExchange -> {
            assertThat(forwardedExchange.getRequest().getHeaders()
                    .getFirst(GatewayHeaders.AUTHENTICATED_USER)).isEqualTo("firebase-user-123");
            return forwardedExchange.getResponse().setComplete();
        }).block();
    }

    @Test
    void rejectsMalformedAuthorizationInsteadOfFallingBackToLocalIdentity() {
        security.setEnabled(false);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Basic invalid"));

        filter.filter(exchange, forwardedExchange -> forwardedExchange.getResponse().setComplete()).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private Jwt firebaseJwt(boolean emailVerified) {
        Instant now = Instant.parse("2026-11-28T17:00:00Z");
        return Jwt.withTokenValue("verified-token")
                .header("alg", "RS256")
                .subject("firebase-user-123")
                .issuedAt(now.minusSeconds(30))
                .expiresAt(now.plusSeconds(300))
                .claim("email_verified", emailVerified)
                .build();
    }
}
