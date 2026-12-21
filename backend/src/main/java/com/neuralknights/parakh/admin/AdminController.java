package com.neuralknights.parakh.admin;

import com.neuralknights.parakh.admin.AdminDtos.AdminFacilityResponse;
import com.neuralknights.parakh.admin.AdminDtos.AdminFacilityUpdateRequest;
import com.neuralknights.parakh.admin.AdminDtos.AdminServiceRequest;
import com.neuralknights.parakh.admin.AdminDtos.AdminServiceResponse;
import com.neuralknights.parakh.common.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin endpoints for /admin, /admin/facility, and /admin/services (requires role ADMIN). */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/facility")
    public AdminFacilityResponse getFacility(@AuthenticationPrincipal AuthenticatedUser admin) {
        return adminService.getMyFacility(admin);
    }

    @PutMapping("/facility")
    public AdminFacilityResponse updateFacility(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @Valid @RequestBody AdminFacilityUpdateRequest request
    ) {
        return adminService.updateMyFacility(admin, request);
    }

    @GetMapping("/services")
    public List<AdminServiceResponse> listServices(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return adminService.listServices(admin, acceptLanguage);
    }

    @PostMapping("/services")
    public AdminServiceResponse createService(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @Valid @RequestBody AdminServiceRequest request,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return adminService.createService(admin, request, acceptLanguage);
    }

    @PutMapping("/services/{id}")
    public AdminServiceResponse updateService(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable long id,
            @Valid @RequestBody AdminServiceRequest request,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return adminService.updateService(admin, id, request, acceptLanguage);
    }

    @DeleteMapping("/services/{id}")
    public ResponseEntity<Void> deleteService(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable long id
    ) {
        adminService.deleteService(admin, id);
        return ResponseEntity.noContent().build();
    }
}
