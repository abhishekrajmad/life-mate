package com.lifemate.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FirebaseJwtDecoderConfigurationTest {

    private static final String PROJECT_ID = "life-mate-auth";
    private static final String ISSUER = "https://securetoken.google.com/" + PROJECT_ID;

    @Test
    void acceptsVerifiedUnexpiredTokenForConfiguredFirebaseProject() {
        var result = FirebaseJwtDecoderConfiguration.firebaseTokenValidator(PROJECT_ID)
                .validate(token(ISSUER, List.of(PROJECT_ID), "firebase-user", true));

        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void rejectsTokenFromAnotherIssuer() {
        var result = FirebaseJwtDecoderConfiguration.firebaseTokenValidator(PROJECT_ID)
                .validate(token("https://attacker.example", List.of(PROJECT_ID), "firebase-user", true));

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void rejectsTokenForAnotherAudience() {
        var result = FirebaseJwtDecoderConfiguration.firebaseTokenValidator(PROJECT_ID)
                .validate(token(ISSUER, List.of("another-project"), "firebase-user", true));

        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    void rejectsUnverifiedEmailAndInvalidSubject() {
        var validator = FirebaseJwtDecoderConfiguration.firebaseTokenValidator(PROJECT_ID);

        assertThat(validator.validate(token(ISSUER, List.of(PROJECT_ID), "firebase-user", false))
                .hasErrors()).isTrue();
        assertThat(validator.validate(token(ISSUER, List.of(PROJECT_ID), " ", true))
                .hasErrors()).isTrue();
        assertThat(validator.validate(token(ISSUER, List.of(PROJECT_ID), "u".repeat(129), true))
                .hasErrors()).isTrue();
    }

    private Jwt token(String issuer, List<String> audience, String subject, boolean emailVerified) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .issuer(issuer)
                .audience(audience)
                .subject(subject)
                .issuedAt(now.minusSeconds(30))
                .expiresAt(now.plusSeconds(300))
                .claim("email_verified", emailVerified)
                .build();
    }
}
