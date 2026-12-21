
package com.neuralknights.parakh.common;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.neuralknights.parakh.admin.AdminController;
import com.neuralknights.parakh.admin.AdminDtos.AdminFacilityResponse;
import com.neuralknights.parakh.admin.AdminService;
import com.neuralknights.parakh.audit.AuditController;
import com.neuralknights.parakh.audit.AuditDtos.AuditResponse;
import com.neuralknights.parakh.audit.AuditService;
import com.neuralknights.parakh.catalog.CatalogController;
import com.neuralknights.parakh.catalog.CatalogDtos.ProcedureDto;
import com.neuralknights.parakh.catalog.CatalogDtos.SpecialtyDto;
import com.neuralknights.parakh.catalog.CatalogService;
import com.neuralknights.parakh.compare.CompareController;
import com.neuralknights.parakh.compare.CompareDtos.CompareResponse;
import com.neuralknights.parakh.compare.CompareService;
import com.neuralknights.parakh.doctor.DoctorController;
import com.neuralknights.parakh.doctor.DoctorRepository;
import com.neuralknights.parakh.doctor.DoctorResponse;
import com.neuralknights.parakh.facility.FacilityController;
import com.neuralknights.parakh.facility.FacilityService;
import com.neuralknights.parakh.health.HealthController;
import com.neuralknights.parakh.plan.PlanController;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = {
                HealthController.class,
                CatalogController.class,
                FacilityController.class,
                DoctorController.class,
                CompareController.class,
                AdminController.class,
                AuditController.class,
                PlanController.class,
                SecurityAuthorizationMvcTest.ProtectedProbeController.class
})
@Import({
                com.neuralknights.parakh.common.SecurityConfig.class,
                JwtAuthFilter.class,
                GlobalExceptionHandler.class,
                SecurityAuthorizationMvcTest.ProtectedProbeController.class
})
@TestPropertySource(properties = {
                "app.jwt-secret=9fK2mP7xQ4vL8nR1sT6wY3zB5cD0eG9h",
                "app.cors-origin=http://localhost:5173"
})
class SecurityAuthorizationMvcTest {

        private static final String SECRET = "9fK2mP7xQ4vL8nR1sT6wY3zB5cD0eG9h";

        @Autowired
        private MockMvc mvc;

        @MockitoBean
        private FacilityService facilityService;

        @MockitoBean
        private DoctorRepository doctorRepository;

        @MockitoBean
        private CatalogService catalogService;

        @MockitoBean
        private CompareService compareService;

        @MockitoBean
        private AdminService adminService;

        @MockitoBean
        private AuditService auditService;

    @MockitoBean
    private com.neuralknights.parakh.ml.CostModelService costModelService;

        @MockitoBean
        private JdbcTemplate jdbcTemplate;

        @Test
        void publicEndpointsRemainAccessibleWithoutAuth() throws Exception {
                when(facilityService.search(
                                any(), any(), any(), any(), any(), any(),
                                any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

                when(facilityService.getServices(eq(41L), any()))
                                .thenReturn(List.of());

                when(compareService.compare(any(), any()))
                                .thenReturn(new CompareResponse(List.of()));

                when(catalogService.listSpecialties())
                                .thenReturn(List.of(
                                                new SpecialtyDto("ORTHO", "Orthopedics", "अस्थिरोग")));

                when(catalogService.listProcedures(null, null))
                                .thenReturn(List.of(
                                                new ProcedureDto(
                                                                "KNEE_REPLACEMENT",
                                                                "Knee Replacement",
                                                                "घुटना प्रत्यारोपण",
                                                                "ORTHO",
                                                                "SURGERY",
                                                                5)));

                mvc.perform(get("/api/v1/health"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("UP"));

                mvc.perform(get("/api/v1/facilities"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.total").value(0));

                mvc.perform(get("/api/v1/facilities/41"))
                                .andExpect(status().isOk());

                mvc.perform(get("/api/v1/facilities/41/services"))
                                .andExpect(status().isOk());

                mvc.perform(get("/api/v1/specialties"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].code").value("ORTHO"));

                when(doctorRepository.findDoctors(any(), any(), any(), any()))
                                .thenReturn(List.of(new DoctorResponse(
                                                5L, "Dr. A. Sharma", "ORTHO", "MS Ortho", 41L,
                                                "District Hospital Vidisha", null, "Mon,Wed,Fri",
                                                "10:00-14:00", 300L, "Hindi,English", true)));

                mvc.perform(get("/api/v1/procedures"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].code").value("KNEE_REPLACEMENT"));

                mvc.perform(get("/api/v1/doctors").param("specialty", "ORTHO"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.items[0].facilityName").value("District Hospital Vidisha"))
                                .andExpect(jsonPath("$.items[0].synthetic").value(true));

                mvc.perform(post("/api/v1/compare")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"facilityIds\":[41,57],\"procedureCode\":\"KNEE_REPLACEMENT\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.results").isArray());
        }

        @ParameterizedTest
        @ValueSource(strings = {
                        "/api/v1/test-protected",
                        "/api/v1/me",
                        "/api/v1/me/profile",
                        "/api/v1/plans",
                        "/api/v1/plans/99",
                        "/api/v1/bill-checks/1",
                        "/api/v1/auth/login",
                        "/api/v1/facilities/41/internal",
                        "/api/v1/compare",
                        "/api/v1/admin/facility",
                        "/api/v1/admin/audit",
                        "/swagger-ui.html",
                        "/v3/api-docs"
        })
        void unallowlistedOrProtectedGetRoutesReturn401WhenUnauthenticated(
                        String path) throws Exception {
                mvc.perform(get(path))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }

        @Test
        void wrongHttpMethodOnFacilitiesCollectionIsDeniedByDefault() throws Exception {
                mvc.perform(post("/api/v1/facilities")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }

        @Test
        void wrongHttpMethodOnPublicCatalogEndpointIsDeniedByDefault() throws Exception {
                mvc.perform(post("/api/v1/specialties")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

                mvc.perform(post("/api/v1/doctors")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }

        @Test
        void doctorEndpointReturns400EnvelopeForPartialCoordinates() throws Exception {
                mvc.perform(get("/api/v1/doctors").param("lat", "23.52"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                                .andExpect(jsonPath("$.error.message").value("lat and lng must be provided together"));

                mvc.perform(get("/api/v1/doctors").param("lat", "NaN").param("lng", "77.8"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                                .andExpect(jsonPath("$.error.message").value("Invalid latitude"));
        }

        @Test
        @SuppressWarnings("unchecked")
        void wrongHttpMethodOnAuthenticatedAdminRouteReturns405Envelope() throws Exception {
                AuthenticatedUser admin = new AuthenticatedUser(7L, "admin@demo.local", "ADMIN", 41L);
                when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(7L)))
                                .thenReturn(List.of(admin));

                mvc.perform(post("/api/v1/admin/facility")
                                .header("Authorization", "Bearer " + tokenFor("7"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                                .andExpect(status().isMethodNotAllowed())
                                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
        }

        @Test
        @SuppressWarnings("unchecked")
        void authenticatedPatientCanAccessNonAdminProtectedRouteButNotAdminRoutes()
                        throws Exception {
                when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(12L)))
                                .thenReturn(List.of(
                                                new AuthenticatedUser(
                                                                12L, "ramesh@demo.local", "PATIENT", null)));

                String patientToken = tokenFor("12");

                mvc.perform(get("/api/v1/test-protected")
                                .header("Authorization", "Bearer " + patientToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.ok").value(true));

                mvc.perform(get("/api/v1/admin/audit")
                                .header("Authorization", "Bearer " + patientToken))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        }

        @Test
        @SuppressWarnings("unchecked")
        void adminTokenPreservesAccessToAdminFacilityAndAudit() throws Exception {
                AuthenticatedUser admin = new AuthenticatedUser(7L, "admin@demo.local", "ADMIN", 41L);

                when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(7L)))
                                .thenReturn(List.of(admin));

                when(adminService.getMyFacility(admin))
                                .thenReturn(new AdminFacilityResponse(
                                                41L, "District Hospital Vidisha", "HOSPITAL", "GOVT",
                                                "Vidisha", "Road", 23.525, 77.808,
                                                true, true, true, new BigDecimal("3.6"),
                                                "OSM", List.of("ORTHO"), 5L, null));

                when(auditService.listForAdmin(eq(41L), anyBoolean()))
                                .thenReturn(new AuditResponse(true, List.of()));

                String adminToken = tokenFor("7");

                mvc.perform(get("/api/v1/admin/facility")
                                .header("Authorization", "Bearer " + adminToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(41));

                mvc.perform(get("/api/v1/admin/audit")
                                .header("Authorization", "Bearer " + adminToken))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.chainValid").value(true));
        }

        @Test
        @SuppressWarnings("unchecked")
        void patientCanReadOwnPlan() throws Exception {
                when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(12L)))
                                .thenReturn(List.of(
                                                new AuthenticatedUser(
                                                                12L, "ramesh@demo.local", "PATIENT", null)));

                when(jdbcTemplate.queryForObject(
                                anyString(), eq(Integer.class), eq(99L), eq(12L)))
                                .thenReturn(1);

                when(jdbcTemplate.queryForMap(anyString(), eq(99L), eq(12L)))
                                .thenReturn(new HashMap<>(Map.of(
                                                "id", 99L,
                                                "title", "My plan",
                                                "budget", 1000L,
                                                "spent", 0L)));

                when(jdbcTemplate.queryForList(anyString(), eq(99L)))
                                .thenReturn(List.of());

                mvc.perform(get("/api/v1/plans/99")
                                .header("Authorization", "Bearer " + tokenFor("12")))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(99))
                                .andExpect(jsonPath("$.title").value("My plan"));
        }

        @Test
        @SuppressWarnings("unchecked")
        void patientCannotReadAnotherUsersPlan() throws Exception {
                when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(12L)))
                                .thenReturn(List.of(
                                                new AuthenticatedUser(
                                                                12L, "ramesh@demo.local", "PATIENT", null)));

                when(jdbcTemplate.queryForObject(
                                anyString(), eq(Integer.class), eq(100L), eq(12L)))
                                .thenReturn(0);

                mvc.perform(get("/api/v1/plans/100")
                                .header("Authorization", "Bearer " + tokenFor("12")))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        }

        @Test
        void corsPreflightForPublicEndpointSucceedsWithoutAuth() throws Exception {
                mvc.perform(options("/api/v1/compare")
                                .header("Origin", "http://localhost:5173")
                                .header("Access-Control-Request-Method", "POST"))
                                .andExpect(status().isOk());
        }

        private String tokenFor(String subject) {
                return Jwts.builder()
                                .subject(subject)
                                .signWith(Keys.hmacShaKeyFor(
                                                SECRET.getBytes(StandardCharsets.UTF_8)))
                                .compact();
        }

        @RestController
        static class ProtectedProbeController {

                @GetMapping("/api/v1/test-protected")
                Map<String, Boolean> probe() {
                        return Map.of("ok", true);
                }
        }
}
