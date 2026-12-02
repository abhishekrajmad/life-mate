package com.lifemate.expense.config;

import org.junit.jupiter.api.Test;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WebConfigTest {

    @Test
    void allowsConfiguredFrontendOriginAndRejectsOthers() {
        ExposedCorsRegistry registry = new ExposedCorsRegistry();
        new WebConfig("http://localhost:5173, https://life-mate-frontend.vercel.app")
                .addCorsMappings(registry);

        CorsConfiguration cors = registry.configurations().get("/api/**");

        assertThat(cors.checkOrigin("https://life-mate-frontend.vercel.app"))
                .isEqualTo("https://life-mate-frontend.vercel.app");
        assertThat(cors.checkOrigin("https://untrusted.example")).isNull();
    }

    private static class ExposedCorsRegistry extends CorsRegistry {

        Map<String, CorsConfiguration> configurations() {
            return getCorsConfigurations();
        }
    }
}
