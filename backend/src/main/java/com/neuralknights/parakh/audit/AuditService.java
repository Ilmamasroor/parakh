package com.neuralknights.parakh.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.neuralknights.parakh.audit.AuditDtos.AuditItemDto;
import com.neuralknights.parakh.audit.AuditDtos.AuditResponse;
import com.neuralknights.parakh.audit.AuditDtos.AuditRow;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append-only SHA-256 hash-chained audit log for administrative operations.
 * Canonical JSON serialization ensures PostgreSQL JSONB key reordering never breaks verification.
 */
@Service
public class AuditService {

    public static final String GENESIS_HASH = "0".repeat(64);
    private static final long CHAIN_ADVISORY_LOCK_ID = 72409131L;
    private static final int MAX_ITEMS = 200;

    private static final ObjectMapper CANONICAL_MAPPER = JsonMapper.builder()
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true)
            .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
            .build();

    private final JdbcTemplate db;

    public AuditService(JdbcTemplate db) {
        this.db = db;
    }

    @Transactional
    public void record(Long userId, String action, String entity, long entityId, Map<String, Object> payload) {
        // Serialize chain appends within PostgreSQL so concurrent edits never fork prev_hash.
        db.queryForObject("SELECT pg_advisory_xact_lock(?)", Object.class, CHAIN_ADVISORY_LOCK_ID);

        List<String> latest = db.query(
                "SELECT hash FROM audit_log ORDER BY id DESC LIMIT 1",
                (rs, n) -> rs.getString("hash").trim()
        );
        String prevHash = latest.isEmpty() ? GENESIS_HASH : latest.get(0);
        String canonicalPayload = canonicalizeMap(payload);
        String hash = computeHash(prevHash, action, entity, entityId, canonicalPayload);

        db.update("""
                INSERT INTO audit_log (user_id, action, entity, entity_id, payload, prev_hash, hash)
                VALUES (?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
                """,
                userId, action, entity, entityId, canonicalPayload, prevHash, hash
        );
    }

    public AuditResponse listForAdmin(Long facilityId, Long adminUserId, boolean verify) {
        Boolean chainValid = verify ? verifyChain() : null;

        List<AuditRow> rows = db.query("""
                SELECT al.id, al.user_id, u.email AS user_email, al.action, al.entity, al.entity_id,
                       al.payload::text AS payload_json, al.prev_hash, al.hash, al.created_at
                FROM audit_log al
                LEFT JOIN users u ON u.id = al.user_id
                WHERE (al.entity = 'facility' AND al.entity_id = ?)
                   OR (al.entity = 'service_price' AND al.payload->>'facilityId' = ?)
                   OR al.user_id = ?
                ORDER BY al.id DESC
                LIMIT ?
                """,
                AuditService::mapRow,
                facilityId,
                String.valueOf(facilityId),
                adminUserId,
                MAX_ITEMS
        );

        List<AuditItemDto> items = rows.stream()
                .map(r -> new AuditItemDto(
                        r.id(),
                        r.action(),
                        r.entity(),
                        r.entityId(),
                        r.userEmail(),
                        r.createdAt(),
                        parsePayloadMap(r.payloadJson()),
                        r.hash(),
                        r.prevHash()
                ))
                .toList();

        return new AuditResponse(chainValid, items);
    }

    public boolean verifyChain() {
        List<AuditRow> all = db.query("""
                SELECT al.id, al.user_id, NULL AS user_email, al.action, al.entity, al.entity_id,
                       al.payload::text AS payload_json, al.prev_hash, al.hash, al.created_at
                FROM audit_log al
                ORDER BY al.id ASC
                """, AuditService::mapRow);
        return isChainValid(all);
    }

    /** Pure verification function over ordered rows (used by both runtime and unit tests). */
    public static boolean isChainValid(List<AuditRow> orderedRows) {
        String expectedPrev = GENESIS_HASH;
        for (AuditRow row : orderedRows) {
            String storedPrev = row.prevHash() == null ? "" : row.prevHash().trim();
            String storedHash = row.hash() == null ? "" : row.hash().trim();
            if (!expectedPrev.equals(storedPrev)) {
                return false;
            }
            String canonicalPayload;
            try {
                canonicalPayload = canonicalizeJson(row.payloadJson());
            } catch (IllegalArgumentException e) {
                return false;
            }
            String computed = computeHash(storedPrev, row.action(), row.entity(), row.entityId(), canonicalPayload);
            if (!computed.equals(storedHash)) {
                return false;
            }
            expectedPrev = storedHash;
        }
        return true;
    }

    public static String computeHash(String prevHash, String action, String entity, long entityId, String canonicalPayload) {
        String input = prevHash + "|" + action + "|" + entity + "|" + entityId + "|" + canonicalPayload;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static String canonicalizeMap(Map<String, Object> payload) {
        try {
            Map<String, Object> sorted = payload == null ? Map.of() : new TreeMap<>(payload);
            String json = CANONICAL_MAPPER.writeValueAsString(sorted);
            return canonicalizeJson(json);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Failed to serialize audit payload", e);
        }
    }

    public static String canonicalizeJson(String json) {
        try {
            JsonNode tree = CANONICAL_MAPPER.readTree(json == null ? "{}" : json);
            Object normalized = CANONICAL_MAPPER.treeToValue(tree, Object.class);
            return CANONICAL_MAPPER.writeValueAsString(normalized);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid JSON in audit payload", e);
        }
    }

    private static Map<String, Object> parsePayloadMap(String json) {
        try {
            return CANONICAL_MAPPER.readValue(json == null ? "{}" : json, new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            return Map.of();
        }
    }

    private static AuditRow mapRow(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        OffsetDateTime at = rs.getObject("created_at", OffsetDateTime.class);
        if (at == null) {
            Timestamp ts = rs.getTimestamp("created_at");
            at = ts == null ? null : ts.toInstant().atOffset(ZoneOffset.UTC);
        }
        return new AuditRow(
                rs.getLong("id"),
                rs.getObject("user_id", Long.class),
                rs.getString("user_email"),
                rs.getString("action"),
                rs.getString("entity"),
                rs.getLong("entity_id"),
                rs.getString("payload_json"),
                rs.getString("prev_hash") == null ? null : rs.getString("prev_hash").trim(),
                rs.getString("hash") == null ? null : rs.getString("hash").trim(),
                at
        );
    }
}
