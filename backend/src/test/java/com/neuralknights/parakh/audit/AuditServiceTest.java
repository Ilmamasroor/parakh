package com.neuralknights.parakh.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neuralknights.parakh.audit.AuditDtos.AuditRow;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class AuditServiceTest {

    @Test
    void validChainPassesVerificationEvenWithReorderedJsonKeys() {
        String p1 = AuditService.canonicalizeMap(Map.of("facilityId", 41, "priceLow", 6000, "priceHigh", 7500));
        String h1 = AuditService.computeHash(AuditService.GENESIS_HASH, "CREATE", "service_price", 10L, p1);
        // Simulate PostgreSQL JSONB returning keys in a different order
        String p1Reordered = "{\"priceHigh\": 7500, \"facilityId\": 41, \"priceLow\": 6000}";

        String p2 = AuditService.canonicalizeMap(Map.of("facilityId", 41, "priceLow", 6500, "priceHigh", 8000));
        String h2 = AuditService.computeHash(h1, "UPDATE", "service_price", 10L, p2);

        List<AuditRow> rows = List.of(
                new AuditRow(1L, 7L, "admin@demo.local", "CREATE", "service_price", 10L, p1Reordered,
                        AuditService.GENESIS_HASH, h1, OffsetDateTime.now()),
                new AuditRow(2L, 7L, "admin@demo.local", "UPDATE", "service_price", 10L, p2,
                        h1, h2, OffsetDateTime.now())
        );

        assertThat(AuditService.isChainValid(rows)).isTrue();
    }

    @Test
    void tamperedPayloadOrBrokenLinkFailsVerification() {
        String p1 = AuditService.canonicalizeMap(Map.of("facilityId", 41, "priceLow", 6000));
        String h1 = AuditService.computeHash(AuditService.GENESIS_HASH, "CREATE", "service_price", 10L, p1);
        String p2 = AuditService.canonicalizeMap(Map.of("facilityId", 41, "priceLow", 6500));
        String h2 = AuditService.computeHash(h1, "UPDATE", "service_price", 10L, p2);

        // Tamper payload in row 1
        List<AuditRow> tamperedPayload = List.of(
                new AuditRow(1L, 7L, "admin@demo.local", "CREATE", "service_price", 10L,
                        "{\"facilityId\":41,\"priceLow\":100}", AuditService.GENESIS_HASH, h1, OffsetDateTime.now()),
                new AuditRow(2L, 7L, "admin@demo.local", "UPDATE", "service_price", 10L,
                        p2, h1, h2, OffsetDateTime.now())
        );
        assertThat(AuditService.isChainValid(tamperedPayload)).isFalse();

        // Tamper prev_hash in row 2
        List<AuditRow> brokenPrev = List.of(
                new AuditRow(1L, 7L, "admin@demo.local", "CREATE", "service_price", 10L,
                        p1, AuditService.GENESIS_HASH, h1, OffsetDateTime.now()),
                new AuditRow(2L, 7L, "admin@demo.local", "UPDATE", "service_price", 10L,
                        p2, "f".repeat(64), h2, OffsetDateTime.now())
        );
        assertThat(AuditService.isChainValid(brokenPrev)).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void recordChainsOntoLatestHashAndLocksChain() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        String prevHash = "a".repeat(64);
        when(db.query(anyString(), any(RowMapper.class))).thenReturn(List.of(prevHash));

        AuditService service = new AuditService(db);
        Map<String, Object> payload = Map.of("facilityId", 41L, "priceLow", 6000L);
        service.record(7L, "CREATE", "service_price", 912L, payload);

        verify(db).queryForObject(anyString(), any(Class.class), any());
        ArgumentCaptor<String> prevCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(db).update(anyString(), any(), any(), any(), any(), any(), prevCaptor.capture(), hashCaptor.capture());

        assertThat(prevCaptor.getValue()).isEqualTo(prevHash);
        String expected = AuditService.computeHash(prevHash, "CREATE", "service_price", 912L,
                AuditService.canonicalizeMap(payload));
        assertThat(hashCaptor.getValue()).isEqualTo(expected);
    }
}
