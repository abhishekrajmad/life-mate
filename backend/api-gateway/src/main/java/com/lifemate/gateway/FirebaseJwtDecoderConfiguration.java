package com.lifemate.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

@Configuration
public class FirebaseJwtDecoderConfiguration {

    private static final String FIREBASE_JWK_SET_URI =
            "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

    @Bean
    ReactiveJwtDecoder firebaseJwtDecoder(GatewaySecurityProperties security) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder
                .withJwkSetUri(FIREBASE_JWK_SET_URI)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(firebaseTokenValidator(security.getFirebaseProjectId()));
        return decoder;
    }

    static OAuth2TokenValidator<Jwt> firebaseTokenValidator(String projectId) {
        String normalizedProjectId = projectId == null ? "" : projectId.trim();
        String expectedIssuer = "https://securetoken.google.com/" + normalizedProjectId;
        OAuth2TokenValidator<Jwt> issuerAndTimeValidator =
                JwtValidators.createDefaultWithIssuer(expectedIssuer);
        OAuth2TokenValidator<Jwt> audienceValidator = token ->
                token.getAudience().contains(normalizedProjectId)
                        ? OAuth2TokenValidatorResult.success()
                        : invalidToken();
        OAuth2TokenValidator<Jwt> verifiedEmailValidator = token ->
                Boolean.TRUE.equals(token.getClaim("email_verified"))
                        ? OAuth2TokenValidatorResult.success()
                        : invalidToken();
        OAuth2TokenValidator<Jwt> subjectValidator = token -> {
            String subject = token.getSubject();
            return subject != null && !subject.isBlank() && subject.length() <= 128
                    ? OAuth2TokenValidatorResult.success()
                    : invalidToken();
        };
        return new DelegatingOAuth2TokenValidator<>(
                issuerAndTimeValidator,
                audienceValidator,
                verifiedEmailValidator,
                subjectValidator);
    }

    private static OAuth2TokenValidatorResult invalidToken() {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "Firebase ID token claims are invalid", null));
    }
}
