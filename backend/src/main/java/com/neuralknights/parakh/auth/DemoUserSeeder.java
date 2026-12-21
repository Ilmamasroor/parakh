package com.neuralknights.parakh.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the two demo accounts after the data is loaded. Passwords come only from environment
 * variables (the repo is public); if a variable is missing, that account is skipped with a warning.
 * Re-running sets the password again, so changing the env var and restarting rotates it.
 */
@Component
@Order(2)
public class DemoUserSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUserSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String adminPassword;
    private final String patientPassword;
    private final long adminFacilityId;

    public DemoUserSeeder(UserRepository users, PasswordEncoder encoder,
                          @Value("${DEMO_ADMIN_PASSWORD:}") String adminPassword,
                          @Value("${DEMO_PATIENT_PASSWORD:}") String patientPassword,
                          @Value("${ADMIN_FACILITY_ID:0}") long adminFacilityId) {
        this.users = users;
        this.encoder = encoder;
        this.adminPassword = adminPassword;
        this.patientPassword = patientPassword;
        this.adminFacilityId = adminFacilityId;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long facilityId = adminFacilityId > 0 && users.facilityExists(adminFacilityId)
                ? Long.valueOf(adminFacilityId) : users.firstFacilityId().orElse(null);
        upsert("admin@demo.local", adminPassword, "ADMIN", facilityId, "DEMO_ADMIN_PASSWORD");
        upsert("patient@demo.local", patientPassword, "PATIENT", null, "DEMO_PATIENT_PASSWORD");
    }

    private void upsert(String email, String password, String role, Long facilityId, String envName) {
        if (password == null || password.length() < 8) {
            log.warn("Demo account {} not created: set {} (8+ characters)", email, envName);
            return;
        }
        if ("ADMIN".equals(role) && facilityId == null) {
            log.warn("Demo admin not created: no facilities loaded yet");
            return;
        }
        var existing = users.findByEmail(email);
        if (existing.isPresent()) {
            users.updatePassword(existing.get().id(), encoder.encode(password));
            log.info("Demo account {} ready", email);
        } else {
            users.insert(email, encoder.encode(password), role, facilityId, "en");
            log.info("Demo account {} created{}", email, facilityId == null ? "" : " for facility " + facilityId);
        }
    }
}
