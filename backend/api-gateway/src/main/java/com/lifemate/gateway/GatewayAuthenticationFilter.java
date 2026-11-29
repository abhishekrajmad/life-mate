package com.lifemate.gateway;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class GatewayAuthenticationFilter implements WebFilter {

    static final String WEBHOOK_PATH = "/api/v1/expenses/webhook/sms";
    static final String WEBHOOK_TOKEN_HEADER = "X-Webhook-Token";
    private static final int MAX_USER_ID_LENGTH = 128;

    private static final byte[] UNAUTHORIZED_BODY =
            "{\"error\":\"Unauthorized\"}".getBytes(StandardCharsets.UTF_8);

    private final GatewaySecurityProperties security;
    private final ReactiveJwtDecoder jwtDecoder;

    public GatewayAuthenticationFilter(
            GatewaySecurityProperties security, ReactiveJwtDecoder jwtDecoder) {
        this.security = security;
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod()) || !path.startsWith("/api/")) {
            return chain.filter(exchange);
        }

        if (WEBHOOK_PATH.equals(path)) {
            return filterWebhook(exchange, chain);
        }

        String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        String token = bearerToken(authorization);
        if (token == null) {
            if (security.isEnabled() || authorization != null) {
                return unauthorized(exchange);
            }
            return forwardAsUser(exchange, chain, security.getLocalUserId());
        }

        return jwtDecoder.decode(token)
                .flatMap(jwt -> {
                    String userId = verifiedUserId(jwt);
                    return userId == null
                            ? unauthorized(exchange)
                            : forwardAsUser(exchange, chain, userId);
                })
                .onErrorResume(JwtException.class, ignored -> unauthorized(exchange));
    }

    private Mono<Void> filterWebhook(ServerWebExchange exchange, WebFilterChain chain) {
        String suppliedToken = exchange.getRequest().getHeaders().getFirst(WEBHOOK_TOKEN_HEADER);
        if (security.isEnabled() && !tokensMatch(suppliedToken, security.getWebhookToken())) {
            return unauthorized(exchange);
        }
        return forwardAsUser(exchange, chain, security.getWebhookUserId());
    }

    private Mono<Void> forwardAsUser(ServerWebExchange exchange, WebFilterChain chain, String userId) {

        ServerWebExchange sanitizedExchange = exchange.mutate()
                .request(request -> request.headers(headers -> {
                    headers.remove(HttpHeaders.AUTHORIZATION);
                    headers.remove(WEBHOOK_TOKEN_HEADER);
                    headers.remove(GatewayHeaders.AUTHENTICATED_USER);
                    headers.set(GatewayHeaders.AUTHENTICATED_USER, userId);
                }))
                .build();
        return chain.filter(sanitizedExchange);
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return exchange.getResponse().writeWith(Mono.just(
                exchange.getResponse().bufferFactory().wrap(UNAUTHORIZED_BODY)));
    }

    private String verifiedUserId(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank() || subject.length() > MAX_USER_ID_LENGTH
                || !Boolean.TRUE.equals(jwt.getClaim("email_verified"))) {
            return null;
        }
        return subject;
    }

    private String bearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        return authorization.substring("Bearer ".length());
    }

    private boolean tokensMatch(String supplied, String expected) {
        if (supplied == null || expected == null || supplied.isBlank() || expected.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                supplied.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }
}
