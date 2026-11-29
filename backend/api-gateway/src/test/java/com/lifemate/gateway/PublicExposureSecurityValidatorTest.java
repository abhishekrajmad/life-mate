package com.lifemate.gateway;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublicExposureSecurityValidatorTest {

    @Test
    void permitsDisabledAuthenticationOnlyOnLoopback() {
        GatewaySecurityProperties security = new GatewaySecurityProperties();

        assertThatCode(() -> new PublicExposureSecurityValidator(security, "127.0.0.1").validate())
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> new PublicExposureSecurityValidator(security, "0.0.0.0").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be enabled");
    }

    @Test
    void enabledAuthenticationRequiresFirebaseProjectAndStrongWebhookToken() {
        GatewaySecurityProperties security = new GatewaySecurityProperties();
        security.setEnabled(true);
        security.setFirebaseProjectId("life-mate-auth");
        security.setWebhookToken("webhook-token-with-at-least-32-characters");

        assertThatCode(() -> new PublicExposureSecurityValidator(security, "0.0.0.0").validate())
                .doesNotThrowAnyException();

        security.setFirebaseProjectId("");
        assertThatThrownBy(() -> new PublicExposureSecurityValidator(security, "0.0.0.0").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GATEWAY_FIREBASE_PROJECT_ID");

        security.setFirebaseProjectId("life-mate-auth");
        security.setWebhookToken("weak");
        assertThatThrownBy(() -> new PublicExposureSecurityValidator(security, "0.0.0.0").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GATEWAY_WEBHOOK_TOKEN");
    }

    @Test
    void rejectsMissingCredentialIdentity() {
        GatewaySecurityProperties security = new GatewaySecurityProperties();
        security.setLocalUserId(" ");

        assertThatThrownBy(() -> new PublicExposureSecurityValidator(security, "127.0.0.1").validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GATEWAY_LOCAL_USER_ID");
    }
}
