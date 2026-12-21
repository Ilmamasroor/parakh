package com.neuralknights.parakh.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neuralknights.parakh.admin.AdminDtos.AdminFacilityResponse;
import com.neuralknights.parakh.admin.AdminDtos.AdminFacilityUpdateRequest;
import com.neuralknights.parakh.admin.AdminDtos.AdminServiceRequest;
import com.neuralknights.parakh.admin.AdminDtos.AdminServiceResponse;
import com.neuralknights.parakh.admin.AdminDtos.ServicePriceRow;
import com.neuralknights.parakh.audit.AuditService;
import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;
import com.neuralknights.parakh.facility.FacilityDtos.FacilityRow;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

class AdminServiceTest {

    private AdminRepository repo;
    private AuditService audit;
    private CacheManager cacheManager;
    private Cache estimatesCache;
    private AdminService service;

    private AuthenticatedUser admin;
    private FacilityRow facility;

    @BeforeEach
    void setUp() {
        repo = mock(AdminRepository.class);
        audit = mock(AuditService.class);
        cacheManager = mock(CacheManager.class);
        estimatesCache = mock(Cache.class);
        when(cacheManager.getCache("estimates")).thenReturn(estimatesCache);
        service = new AdminService(repo, audit, cacheManager);

        admin = new AuthenticatedUser(7L, "admin@demo.local", "ADMIN", 41L);
        facility = new FacilityRow(41L, "District Hospital Vidisha", "HOSPITAL", "GOVT",
                "Vidisha", "Station Road", 23.525, 77.808, true, true, new BigDecimal("3.6"), "OSM");
    }

    @Test
    void getMyFacilityIncludesDashboardCounts() {
        OffsetDateTime updated = OffsetDateTime.now();
        when(repo.findFacilityById(41L)).thenReturn(Optional.of(facility));
        when(repo.findFacilitySpecialties(41L)).thenReturn(List.of("GENMED", "ORTHO"));
        when(repo.countServices(41L)).thenReturn(12L);
        when(repo.findLastPriceUpdate(41L)).thenReturn(updated);

        AdminFacilityResponse resp = service.getMyFacility(admin);
        assertThat(resp.id()).isEqualTo(41L);
        assertThat(resp.serviceCount()).isEqualTo(12L);
        assertThat(resp.lastPriceUpdate()).isEqualTo(updated);
        assertThat(resp.specialties()).containsExactly("GENMED", "ORTHO");
    }

    @Test
    void createServiceWritesAuditAndEvictsCache() {
        when(repo.findProcedureIdByCode("MRI_KNEE")).thenReturn(Optional.of(20L));
        when(repo.existsServiceKey(41L, 20L, "NA", null)).thenReturn(false);
        when(repo.insertService(41L, 20L, "NA", 6000L, 7500L, true)).thenReturn(912L);
        ServicePriceRow saved = new ServicePriceRow(912L, 41L, 20L, "MRI_KNEE",
                "MRI, knee", "घुटने का एमआरआई", "NA", 6000L, 7500L, true, false, OffsetDateTime.now());
        when(repo.findServiceById(912L)).thenReturn(Optional.of(saved));

        AdminServiceResponse resp = service.createService(
                admin, new AdminServiceRequest("MRI_KNEE", "NA", 6000L, 7500L, true), "en");

        assertThat(resp.id()).isEqualTo(912L);
        assertThat(resp.priceLow()).isEqualTo(6000L);
        verify(audit).record(eq(7L), eq("CREATE"), eq("service_price"), eq(912L), any());
        verify(estimatesCache).clear();
    }

    @Test
    void createServiceRejectsPriceHighLessThanLowAndDuplicates() {
        assertThatThrownBy(() -> service.createService(
                admin, new AdminServiceRequest("MRI_KNEE", "NA", 9000L, 7000L, true), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "priceHigh");

        when(repo.findProcedureIdByCode("MRI_KNEE")).thenReturn(Optional.of(20L));
        when(repo.existsServiceKey(41L, 20L, "NA", null)).thenReturn(true);
        assertThatThrownBy(() -> service.createService(
                admin, new AdminServiceRequest("MRI_KNEE", "NA", 6000L, 7500L, true), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void updateAndDeleteServiceForbidOtherFacility() {
        ServicePriceRow other = new ServicePriceRow(50L, 99L, 20L, "MRI_KNEE",
                "MRI, knee", "घुटने का एमआरआई", "NA", 6000L, 7500L, true, false, OffsetDateTime.now());
        when(repo.findServiceById(50L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.updateService(
                admin, 50L, new AdminServiceRequest("MRI_KNEE", "NA", 6500L, 8000L, true), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.FORBIDDEN);

        assertThatThrownBy(() -> service.deleteService(admin, 50L))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void adminWithoutAssignedFacilityIsForbidden() {
        AuthenticatedUser unassigned = new AuthenticatedUser(8L, "orphan@demo.local", "ADMIN", null);
        assertThatThrownBy(() -> service.getMyFacility(unassigned))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void updateMyFacilityValidatesSpecialtiesAndAudits() {
        when(repo.findFacilityById(41L)).thenReturn(Optional.of(facility));
        when(repo.findFacilitySpecialties(41L)).thenReturn(List.of("ORTHO"));
        when(repo.findSpecialtyIdsByCodes(any())).thenReturn(Map.of("ORTHO", 2L));
        when(repo.countServices(41L)).thenReturn(5L);

        AdminFacilityUpdateRequest badReq = new AdminFacilityUpdateRequest(
                "Updated", "HOSPITAL", "GOVT", "Vidisha", "Road", 23.5, 77.8, true, true, List.of("UNKNOWN_SPEC"));
        assertThatThrownBy(() -> service.updateMyFacility(admin, badReq))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "specialties");

        AdminFacilityUpdateRequest okReq = new AdminFacilityUpdateRequest(
                "Updated", "HOSPITAL", "GOVT", "Vidisha", "Road", 23.5, 77.8, true, true, List.of("ortho"));
        AdminFacilityResponse resp = service.updateMyFacility(admin, okReq);
        assertThat(resp.id()).isEqualTo(41L);
        verify(repo).updateFacility(eq(41L), eq("Updated"), eq("HOSPITAL"), eq("GOVT"),
                eq("Vidisha"), eq("Road"), eq(23.5), eq(77.8), eq(true), eq(true));
        verify(audit).record(eq(7L), eq("UPDATE"), eq("facility"), eq(41L), any());
        verify(estimatesCache).clear();
    }

    @Test
    void createServiceTranslatesDuplicateKeyExceptionToConflict() {
        when(repo.findProcedureIdByCode("MRI_KNEE")).thenReturn(Optional.of(20L));
        when(repo.existsServiceKey(41L, 20L, "NA", null)).thenReturn(false);
        when(repo.insertService(41L, 20L, "NA", 6000L, 7500L, true))
                .thenThrow(new DuplicateKeyException("duplicate key value violates unique constraint"));

        assertThatThrownBy(() -> service.createService(
                admin, new AdminServiceRequest("mri_knee", "NA", 6000L, 7500L, true), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "code").containsExactly(HttpStatus.CONFLICT, "CONFLICT");
    }

    @Test
    void updateServiceTranslatesDuplicateKeyExceptionToConflict() {
        ServicePriceRow own = new ServicePriceRow(50L, 41L, 20L, "MRI_KNEE",
                "MRI, knee", "घुटने का एमआरआई", "NA", 6000L, 7500L, true, false, OffsetDateTime.now());
        when(repo.findServiceById(50L)).thenReturn(Optional.of(own));
        when(repo.findProcedureIdByCode("MRI_KNEE")).thenReturn(Optional.of(20L));
        when(repo.existsServiceKey(41L, 20L, "PRIVATE", 50L)).thenReturn(false);
        when(repo.updateService(50L, 41L, 20L, "PRIVATE", 8000L, 9500L, true))
                .thenThrow(new DuplicateKeyException("duplicate key value violates unique constraint"));

        assertThatThrownBy(() -> service.updateService(
                admin, 50L, new AdminServiceRequest("mri_knee", "private", 8000L, 9500L, true), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "code").containsExactly(HttpStatus.CONFLICT, "CONFLICT");
    }

    @Test
    void updateAndDeleteHandleZeroAffectedRowsAsNotFound() {
        ServicePriceRow own = new ServicePriceRow(50L, 41L, 20L, "MRI_KNEE",
                "MRI, knee", "घुटने का एमआरआई", "NA", 6000L, 7500L, true, false, OffsetDateTime.now());
        when(repo.findServiceById(50L)).thenReturn(Optional.of(own));
        when(repo.findProcedureIdByCode("MRI_KNEE")).thenReturn(Optional.of(20L));
        when(repo.existsServiceKey(41L, 20L, "NA", 50L)).thenReturn(false);
        when(repo.updateService(50L, 41L, 20L, "NA", 6500L, 8000L, true)).thenReturn(0);
        when(repo.deleteService(50L, 41L)).thenReturn(0);

        assertThatThrownBy(() -> service.updateService(
                admin, 50L, new AdminServiceRequest("MRI_KNEE", "NA", 6500L, 8000L, true), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.NOT_FOUND, "id");

        assertThatThrownBy(() -> service.deleteService(admin, 50L))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.NOT_FOUND, "id");
    }

    @Test
    void updateAndDeleteRejectMissingAndInvalidIdsAndInvalidRoom() {
        when(repo.findServiceById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateService(
                admin, 999L, new AdminServiceRequest("MRI_KNEE", "NA", 6000L, 7000L, true), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.NOT_FOUND);

        assertThatThrownBy(() -> service.deleteService(admin, 999L))
                .isInstanceOf(ApiException.class)
                .extracting("status").isEqualTo(HttpStatus.NOT_FOUND);

        assertThatThrownBy(() -> service.deleteService(admin, 0L))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "id");

        assertThatThrownBy(() -> service.createService(
                admin, new AdminServiceRequest("MRI_KNEE", "LUXURY", 6000L, 7000L, true), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "roomCategory");

        assertThatThrownBy(() -> service.createService(
                admin, new AdminServiceRequest("MRI_KNEE", "NA", -10L, 7000L, true), "en"))
                .isInstanceOf(ApiException.class)
                .extracting("status", "field").containsExactly(HttpStatus.BAD_REQUEST, "priceLow");
    }

    @Test
    void deleteServiceScopesRepositoryCallToAdminFacility() {
        ServicePriceRow own = new ServicePriceRow(50L, 41L, 20L, "MRI_KNEE",
                "MRI, knee", "घुटने का एमआरआई", "NA", 6000L, 7500L, true, false, OffsetDateTime.now());
        when(repo.findServiceById(50L)).thenReturn(Optional.of(own));
        when(repo.deleteService(50L, 41L)).thenReturn(1);

        service.deleteService(admin, 50L);

        verify(repo).deleteService(50L, 41L);
        verify(audit).record(eq(7L), eq("DELETE"), eq("service_price"), eq(50L), any());
        verify(estimatesCache).clear();
    }

    @Test
    void repositoryUpdateAndDeleteIncludeFacilityIdCondition() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        when(db.update(anyString(), any(), any(), any(), any(), any(), any(), any())).thenReturn(1);
        when(db.update(anyString(), any(), any())).thenReturn(0);

        AdminRepository realRepo = new AdminRepository(db);
        int updated = realRepo.updateService(50L, 41L, 20L, "NA", 6000L, 7000L, true);
        int deleted = realRepo.deleteService(50L, 99L);

        assertThat(updated).isEqualTo(1);
        assertThat(deleted).isZero();

        ArgumentCaptor<String> updateSql = ArgumentCaptor.forClass(String.class);
        verify(db).update(updateSql.capture(), eq(20L), eq("NA"), eq(6000L), eq(7000L), eq(true), eq(50L), eq(41L));
        assertThat(updateSql.getValue()).contains("WHERE id = ? AND facility_id = ?");

        ArgumentCaptor<String> deleteSql = ArgumentCaptor.forClass(String.class);
        verify(db).update(deleteSql.capture(), eq(50L), eq(99L));
        assertThat(deleteSql.getValue()).contains("WHERE id = ? AND facility_id = ?");
    }
}
