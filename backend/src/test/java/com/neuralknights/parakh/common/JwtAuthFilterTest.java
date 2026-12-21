package com.neuralknights.parakh.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class JwtAuthFilterTest {

    private static final String VALID_SECRET =
            "9fK2mP7xQ4vL8nR1sT6wY3zB5cD0eG9h";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returns503WhenDatabaseFailsDuringBearerTokenValidation() throws Exception {
        JdbcTemplate db = mock(JdbcTemplate.class);
        FilterChain chain = mock(FilterChain.class);

        String subject = "patient@example.com";
        String token = Jwts.builder()
                .subject(subject)
                .signWith(JwtAuthFilter.validateAndBuildKey(VALID_SECRET))
                .compact();

        doAnswer(invocation -> {
            throw new DataAccessResourceFailureException("simulated database failure");
        }).when(db).query(
                anyString(),
                org.mockito.ArgumentMatchers.<RowMapper<AuthenticatedUser>>any(),
                any(Object[].class)
        );

        JwtAuthFilter filter = new JwtAuthFilter(VALID_SECRET, db);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);

        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentAsString())
                .contains("SERVICE_UNAVAILABLE")
                .contains("Authentication service temporarily unavailable")
                .doesNotContain("simulated database failure");

        verify(chain, never()).doFilter(any(), any());
    }
}