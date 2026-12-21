package com.neuralknights.parakh.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;

class JwtSecretValidationTest {

    private static final String VALID_SECRET = "9fK2mP7xQ4vL8nR1sT6wY3zB5cD0eG9h";

    @Test
    void rejectsNullSecretWithoutLeakingValue() {
        assertThatThrownBy(() -> new JwtAuthFilter(null, mock(JdbcTemplate.class)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be configured");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t\n"})
    void rejectsBlankSecrets(String secret) {
        assertThatThrownBy(() -> JwtAuthFilter.validateAndBuildKey(secret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non-blank");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "short",
            "31-byte-secret-value-1234567890",
            "          short-padded          "
    })
    void rejectsSecretsShorterThan32BytesWithoutLeakingSecret(String secret) {
        String trimmed = secret.trim();
        assertThatThrownBy(() -> JwtAuthFilter.validateAndBuildKey(secret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes")
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(trimmed));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "change-me-in-env-at-least-32-characters",
            "CHANGE-ME-IN-ENV-AT-LEAST-32-CHARACTERS",
            "change-me-to-something-else-32-bytes-long",
            "changeme-secret-value-at-least-32-bytes",
            "replace-with-a-secure-random-secret-key",
            "placeholder-jwt-secret-with-32-plus-bytes",
            "your-secret-key-change-me-at-least-32-chars",
            "your-jwt-secret-must-be-at-least-32-bytes",
            "set-in-env-jwt-secret-placeholder-value-1"
    })
    void rejectsKnownPlaceholderSecretsWithoutLeakingSecret(String secret) {
        assertThatThrownBy(() -> JwtAuthFilter.validateAndBuildKey(secret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("placeholder")
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(secret));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            "01234560123456012345601234560123",
            "abababababababababababababababab"
    })
    void rejectsLowEntropyRepeatedSecretsWithoutLeakingSecret(String secret) {
        assertThatThrownBy(() -> JwtAuthFilter.validateAndBuildKey(secret))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("too weak")
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(secret));
    }

    @Test
    void acceptsStrong32ByteSecret() {
        SecretKey key = JwtAuthFilter.validateAndBuildKey(VALID_SECRET);
        assertThat(key).isNotNull();
        assertThat(key.getEncoded()).hasSize(32);
    }
}
