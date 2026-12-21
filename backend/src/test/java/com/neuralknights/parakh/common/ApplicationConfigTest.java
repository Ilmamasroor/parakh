package com.neuralknights.parakh.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.PlaceholderResolutionException;

import java.util.HashMap;
import java.util.Map;

class ApplicationConfigTest {

    private static final String VALID_SECRET = "9fK2mP7xQ4vL8nR1sT6wY3zB5cD0eG9h";

    @ParameterizedTest
    @ValueSource(strings = {"", "prod"})
    void nonLocalProfilesFailWhenJwtSecretOrDbEnvVarsAreMissing(String profile) {
        assertThatThrownBy(() -> loadContext(profile, Map.of(
                "DATABASE_URL", "jdbc:postgresql://db.example:5432/parakh",
                "DB_USER", "prod_user",
                "DB_PASSWORD", "prod_pass"
        ))).hasRootCauseInstanceOf(PlaceholderResolutionException.class)
                .hasStackTraceContaining("JWT_SECRET");

        assertThatThrownBy(() -> loadContext(profile, Map.of(
                "DB_USER", "prod_user",
                "DB_PASSWORD", "prod_pass",
                "JWT_SECRET", VALID_SECRET
        ))).hasRootCauseInstanceOf(PlaceholderResolutionException.class)
                .hasStackTraceContaining("DATABASE_URL");

        assertThatThrownBy(() -> loadContext(profile, Map.of(
                "DATABASE_URL", "jdbc:postgresql://db.example:5432/parakh",
                "DB_PASSWORD", "prod_pass",
                "JWT_SECRET", VALID_SECRET
        ))).hasRootCauseInstanceOf(PlaceholderResolutionException.class)
                .hasStackTraceContaining("DB_USER");

        assertThatThrownBy(() -> loadContext(profile, Map.of(
                "DATABASE_URL", "jdbc:postgresql://db.example:5432/parakh",
                "DB_USER", "prod_user",
                "JWT_SECRET", VALID_SECRET
        ))).hasRootCauseInstanceOf(PlaceholderResolutionException.class)
                .hasStackTraceContaining("DB_PASSWORD");
    }

    @Test
    void prodProfileRejectsOldHardcodedPlaceholderJwtSecret() {
        String oldDefault = "change-me-in-env-at-least-32-characters";
        assertThatThrownBy(() -> loadContext("prod", Map.of(
                "DATABASE_URL", "jdbc:postgresql://db.example:5432/parakh",
                "DB_USER", "prod_user",
                "DB_PASSWORD", "prod_pass",
                "JWT_SECRET", oldDefault
        ))).hasRootCauseInstanceOf(IllegalStateException.class)
                .satisfies(ex -> assertThat(ex.getCause().getMessage()).doesNotContain(oldDefault));
    }

    @Test
    void prodProfileStartsWhenAllRequiredEnvVarsAreConfigured() {
        try (var ctx = loadContext("prod", Map.of(
                "DATABASE_URL", "jdbc:postgresql://db.example:5432/parakh",
                "DB_USER", "prod_user",
                "DB_PASSWORD", "prod_pass",
                "JWT_SECRET", VALID_SECRET
        ))) {
            ResolvedConfig cfg = ctx.getBean(ResolvedConfig.class);
            assertThat(cfg.url()).isEqualTo("jdbc:postgresql://db.example:5432/parakh");
            assertThat(cfg.username()).isEqualTo("prod_user");
            assertThat(cfg.password()).isEqualTo("prod_pass");
            assertThat(ctx.getBean(JwtAuthFilter.class)).isNotNull();
        }
    }

    @Test
    void localProfileSuppliesDefaultDbCredentialsButStillRequiresJwtSecret() {
        assertThatThrownBy(() -> loadContext("local", Map.of()))
                .hasRootCauseInstanceOf(PlaceholderResolutionException.class)
                .hasStackTraceContaining("JWT_SECRET");

        try (var ctx = loadContext("local", Map.of("JWT_SECRET", VALID_SECRET))) {
            ResolvedConfig cfg = ctx.getBean(ResolvedConfig.class);
            assertThat(cfg.url()).isEqualTo("jdbc:postgresql://localhost:5432/parakh");
            assertThat(cfg.username()).isEqualTo("parakh");
            assertThat(cfg.password()).isEqualTo("parakh");
        }
    }

    @Test
    void localProfileAllowsOverridingDefaultDbCredentials() {
        try (var ctx = loadContext("local", Map.of(
                "DATABASE_URL", "jdbc:postgresql://custom-host:5433/custom_db",
                "DB_USER", "custom_user",
                "DB_PASSWORD", "custom_pass",
                "JWT_SECRET", VALID_SECRET
        ))) {
            ResolvedConfig cfg = ctx.getBean(ResolvedConfig.class);
            assertThat(cfg.url()).isEqualTo("jdbc:postgresql://custom-host:5433/custom_db");
            assertThat(cfg.username()).isEqualTo("custom_user");
            assertThat(cfg.password()).isEqualTo("custom_pass");
        }
    }

    private AnnotationConfigApplicationContext loadContext(String profile, Map<String, Object> envVars) {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.getEnvironment().getPropertySources().remove("systemEnvironment");
        Map<String, Object> props = new HashMap<>(envVars);
        if (!profile.isBlank()) {
            props.put("spring.profiles.active", profile);
        }
        ctx.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test-env", props));
        new ConfigDataApplicationContextInitializer().initialize(ctx);
        ctx.register(ConfigProbe.class);
        ctx.refresh();
        return ctx;
    }

    record ResolvedConfig(String url, String username, String password) {}

    @Configuration
    static class ConfigProbe {
        @Bean
        static PropertySourcesPlaceholderConfigurer propertyConfigurer() {
            return new PropertySourcesPlaceholderConfigurer();
        }

        @Bean
        ResolvedConfig resolvedConfig(
                @Value("${spring.datasource.url}") String url,
                @Value("${spring.datasource.username}") String username,
                @Value("${spring.datasource.password}") String password
        ) {
            return new ResolvedConfig(url, username, password);
        }

        @Bean
        JwtAuthFilter jwtAuthFilter(@Value("${app.jwt-secret}") String secret) {
            return new JwtAuthFilter(secret, mock(JdbcTemplate.class));
        }
    }
}
