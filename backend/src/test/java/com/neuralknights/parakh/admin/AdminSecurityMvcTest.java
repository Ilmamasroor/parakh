package com.neuralknights.parakh.admin;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.neuralknights.parakh.admin.AdminDtos.AdminFacilityResponse;
import com.neuralknights.parakh.common.AuthenticatedUser;
import com.neuralknights.parakh.common.GlobalExceptionHandler;
import com.neuralknights.parakh.common.JwtAuthFilter;
import com.neuralknights.parakh.common.SecurityConfig;
import com.neuralknights.parakh.facility.FacilityController;
import com.neuralknights.parakh.facility.FacilityService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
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

@WebMvcTest(controllers = {AdminController.class, FacilityController.class})
@Import({SecurityConfig.class, JwtAuthFilter.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = {
        "app.jwt-secret=test-secret-key-with-at-least-32-characters-12345",
        "app.cors-origin=http://localhost:5173"
})
class AdminSecurityMvcTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-characters-12345";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AdminService adminService;

    @MockitoBean
    private FacilityService facilityService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void unauthenticatedAdminRequestReturns401Envelope() throws Exception {
        mvc.perform(get("/api/v1/admin/facility"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void patientTokenOnAdminEndpointReturns403Envelope() throws Exception {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(12L)))
                .thenReturn(List.of(new AuthenticatedUser(12L, "ramesh@demo.local", "PATIENT", null)));

        mvc.perform(get("/api/v1/admin/services")
                        .header("Authorization", "Bearer " + tokenFor("12")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void adminTokenAllowsAccessToAdminFacility() throws Exception {
        AuthenticatedUser admin = new AuthenticatedUser(7L, "admin@demo.local", "ADMIN", 41L);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(7L)))
                .thenReturn(List.of(admin));
        when(adminService.getMyFacility(admin)).thenReturn(new AdminFacilityResponse(
                41L, "District Hospital Vidisha", "HOSPITAL", "GOVT", "Vidisha", "Road",
                23.525, 77.808, true, true, true, new BigDecimal("3.6"), "OSM",
                List.of("ORTHO"), 5L, null
        ));

        mvc.perform(get("/api/v1/admin/facility")
                        .header("Authorization", "Bearer " + tokenFor("7")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(41))
                .andExpect(jsonPath("$.serviceCount").value(5));
    }

    @Test
    void nonNumericFacilityIdReturns400ValidationEnvelope() throws Exception {
        mvc.perform(get("/api/v1/facilities/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("id"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void oversizedFacilityAddressReturns400ValidationEnvelope() throws Exception {
        AuthenticatedUser admin = new AuthenticatedUser(7L, "admin@demo.local", "ADMIN", 41L);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(7L)))
                .thenReturn(List.of(admin));

        String longAddress = "A".repeat(501);
        String body = """
                {
                  "name": "District Hospital Vidisha",
                  "type": "HOSPITAL",
                  "category": "GOVT",
                  "city": "Vidisha",
                  "address": "%s",
                  "lat": 23.525,
                  "lng": 77.808,
                  "pmjayEmpanelled": true,
                  "hasEmergency": true
                }
                """.formatted(longAddress);

        mvc.perform(put("/api/v1/admin/facility")
                        .header("Authorization", "Bearer " + tokenFor("7"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.field").value("address"));
    }

    private String tokenFor(String subject) {
        return Jwts.builder()
                .subject(subject)
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}
