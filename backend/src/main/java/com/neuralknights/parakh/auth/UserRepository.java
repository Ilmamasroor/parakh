package com.neuralknights.parakh.auth;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    public record UserRow(Long id, String email, String passwordHash, String role, Long facilityId, String language) {}

    public record ProfileRow(String ageBand, String homeCity, Boolean hasPmjayCard, String conditionsNote,
                             Timestamp consentAt) {}

    private final JdbcTemplate db;

    public UserRepository(JdbcTemplate db) {
        this.db = db;
    }

    private static final String COLS = "id, email, password_hash, role, facility_id, language";

    private static UserRow map(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new UserRow(rs.getLong("id"), rs.getString("email"), rs.getString("password_hash"),
                rs.getString("role"), rs.getObject("facility_id", Long.class), rs.getString("language"));
    }

    public Optional<UserRow> findByEmail(String email) {
        List<UserRow> rows = db.query("SELECT " + COLS + " FROM users WHERE LOWER(email) = LOWER(?)",
                (rs, n) -> map(rs), email);
        return rows.stream().findFirst();
    }

    public Optional<UserRow> findById(long id) {
        List<UserRow> rows = db.query("SELECT " + COLS + " FROM users WHERE id = ?", (rs, n) -> map(rs), id);
        return rows.stream().findFirst();
    }

    public boolean emailExists(String email) {
        Integer n = db.queryForObject("SELECT COUNT(*) FROM users WHERE LOWER(email) = LOWER(?)", Integer.class, email);
        return n != null && n > 0;
    }

    public UserRow insert(String email, String passwordHash, String role, Long facilityId, String language) {
        var keys = new GeneratedKeyHolder();
        db.update(con -> {
            var ps = con.prepareStatement(
                    "INSERT INTO users (email, password_hash, role, facility_id, language) VALUES (?, ?, ?, ?, ?)",
                    new String[] {"id"});
            ps.setString(1, email);
            ps.setString(2, passwordHash);
            ps.setString(3, role);
            ps.setObject(4, facilityId);
            ps.setString(5, language);
            return ps;
        }, keys);
        long id = keys.getKey().longValue();
        return new UserRow(id, email, passwordHash, role, facilityId, language);
    }

    public void updatePassword(long id, String passwordHash) {
        db.update("UPDATE users SET password_hash = ? WHERE id = ?", passwordHash, id);
    }

    public void delete(long id) {
        db.update("DELETE FROM users WHERE id = ?", id);
    }

    public Optional<ProfileRow> findProfile(long userId) {
        return db.query("SELECT age_band, home_city, has_pmjay_card, conditions_note, consent_at "
                        + "FROM health_profiles WHERE user_id = ?",
                (rs, n) -> new ProfileRow(rs.getString("age_band"), rs.getString("home_city"),
                        rs.getObject("has_pmjay_card", Boolean.class), rs.getString("conditions_note"),
                        rs.getTimestamp("consent_at")), userId).stream().findFirst();
    }

    public void upsertProfile(long userId, String ageBand, String homeCity, Boolean hasPmjayCard, String conditionsNote) {
        db.update("""
                INSERT INTO health_profiles (user_id, age_band, home_city, has_pmjay_card, conditions_note, consent_at)
                VALUES (?, ?, ?, ?, ?, now())
                ON CONFLICT (user_id) DO UPDATE SET age_band = EXCLUDED.age_band, home_city = EXCLUDED.home_city,
                    has_pmjay_card = EXCLUDED.has_pmjay_card, conditions_note = EXCLUDED.conditions_note,
                    consent_at = now()""", userId, ageBand, homeCity, hasPmjayCard, conditionsNote);
    }

    public void deleteProfile(long userId) {
        db.update("DELETE FROM health_profiles WHERE user_id = ?", userId);
    }

    public Optional<Long> firstFacilityId() {
        return db.queryForList("SELECT id FROM facilities ORDER BY id LIMIT 1", Long.class).stream().findFirst();
    }

    public boolean facilityExists(long id) {
        Integer n = db.queryForObject("SELECT COUNT(*) FROM facilities WHERE id = ?", Integer.class, id);
        return n != null && n > 0;
    }
}
