package com.neuralknights.parakh.plan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.neuralknights.parakh.common.AuthenticatedUser;
import com.neuralknights.parakh.common.GlobalExceptionHandler;
import com.neuralknights.parakh.common.JwtAuthFilter;
import com.neuralknights.parakh.common.SecurityConfig;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {PlanController.class, PlanResourceController.class})
@Import({SecurityConfig.class, JwtAuthFilter.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = {
        "app.jwt-secret=9fK2mP7xQ4vL8nR1sT6wY3zB5cD0eG9h",
        "app.cors-origin=http://localhost:5173"
})
class PlanValidationMvcTest {

    private static final String SECRET = "9fK2mP7xQ4vL8nR1sT6wY3zB5cD0eG9h";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JdbcTemplate jdbc;

    private String token;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(jdbc.query(anyString(), any(RowMapper.class), eq(12L)))
                .thenReturn(List.of(new AuthenticatedUser(12L, "ramesh@demo.local", "PATIENT", null)));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(99L), eq(12L)))
                .thenReturn(1);
        token = Jwts.builder()
                .subject("12")
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    void createPlanReturnsStandard400ForInvalidTitleBudgetOrEstimateId() throws Exception {
        mvc.perform(post("/api/v1/plans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("title"));

        mvc.perform(post("/api/v1/plans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Knee plan\",\"budget\":\"not-a-long\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("budget"));

        mvc.perform(post("/api/v1/plans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Knee plan\",\"budget\":123.45}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("budget"));

        mvc.perform(post("/api/v1/plans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Knee plan\",\"estimateId\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("estimateId"));
    }

    @Test
    void missingPlanReturnsStandard404AcrossGetPatchDelete() throws Exception {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(100L), eq(12L)))
                .thenReturn(0);
        when(jdbc.update(anyString(), eq(100L), eq(12L))).thenReturn(0);

        mvc.perform(get("/api/v1/plans/100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));

        mvc.perform(patch("/api/v1/plans/100")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Updated\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));

        mvc.perform(delete("/api/v1/plans/100")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    void planItemRejectsInvalidLocalDateAndNonBooleanDone() throws Exception {
        mvc.perform(post("/api/v1/plans/99/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Consult\",\"dueDate\":\"2026-13-45\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("dueDate"));

        mvc.perform(patch("/api/v1/plans/99/items/5")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"done\":\"maybe\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("done"));
    }

    @Test
    void expenseValidatesCategoryAmountAndSpentOnAndNormalizesCase() throws Exception {
        mvc.perform(post("/api/v1/plans/99/expenses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"BAD\",\"amount\":500,\"spentOn\":\"2026-12-21\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("category"));

        mvc.perform(post("/api/v1/plans/99/expenses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"TEST\",\"amount\":\"abc\",\"spentOn\":\"2026-12-21\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("amount"));

        mvc.perform(post("/api/v1/plans/99/expenses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"TEST\",\"amount\":500,\"spentOn\":\"not-a-date\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("spentOn"));

        when(jdbc.queryForObject(anyString(), eq(Long.class), any(), any(), any(), any(), any()))
                .thenReturn(42L);

        mvc.perform(post("/api/v1/plans/99/expenses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"treatment\",\"amount\":500,\"spentOn\":\"2026-12-21\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.category").value("TREATMENT"));
    }

    @Test
    void reminderRejectsInvalidOffsetDateTimeAndMissingDeleteReturnsStandard404() throws Exception {
        mvc.perform(post("/api/v1/plans/99/reminders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Fast\",\"remindAt\":\"2026-12-27\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("remindAt"));

        mvc.perform(patch("/api/v1/plans/99/reminders/5")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remindAt\":\"bad-timestamp\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("remindAt"));

        when(jdbc.update(anyString(), eq(5L), eq(99L))).thenReturn(0);
        mvc.perform(delete("/api/v1/plans/99/items/5")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));

        mvc.perform(delete("/api/v1/plans/99/expenses/5")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));

        mvc.perform(delete("/api/v1/plans/99/reminders/5")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }
}
