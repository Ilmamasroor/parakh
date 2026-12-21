
package com.neuralknights.parakh.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neuralknights.parakh.audit.AuditDtos.AuditResponse;
import com.neuralknights.parakh.audit.AuditDtos.AuditRow;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class AuditServiceTest {

        @Test
        void validChainPassesVerificationEvenWithReorderedJsonKeys() {
                String p1 = AuditService.canonicalizeMap(
                                Map.of("facilityId", 41, "priceLow", 6000, "priceHigh", 7500));
                String h1 = AuditService.computeHash(
                                AuditService.GENESIS_HASH, "CREATE", "service_price", 10L, p1);

                String p1Reordered = "{\"priceHigh\": 7500, \"facilityId\": 41, \"priceLow\": 6000}";

                String p2 = AuditService.canonicalizeMap(
                                Map.of("facilityId", 41, "priceLow", 6500, "priceHigh", 8000));
                String h2 = AuditService.computeHash(
                                h1, "UPDATE", "service_price", 10L, p2);

                List<AuditRow> rows = List.of(
                                new AuditRow(1L, 7L, "admin@demo.local", "CREATE",
                                                "service_price", 10L, p1Reordered,
                                                AuditService.GENESIS_HASH, h1, OffsetDateTime.now()),
                                new AuditRow(2L, 7L, "admin@demo.local", "UPDATE",
                                                "service_price", 10L, p2,
                                                h1, h2, OffsetDateTime.now()));

                assertThat(AuditService.isChainValid(rows)).isTrue();
        }

        @Test
        void tamperedPayloadOrBrokenLinkFailsVerification() {
                String p1 = AuditService.canonicalizeMap(
                                Map.of("facilityId", 41, "priceLow", 6000));
                String h1 = AuditService.computeHash(
                                AuditService.GENESIS_HASH, "CREATE", "service_price", 10L, p1);

                String p2 = AuditService.canonicalizeMap(
                                Map.of("facilityId", 41, "priceLow", 6500));
                String h2 = AuditService.computeHash(
                                h1, "UPDATE", "service_price", 10L, p2);

                List<AuditRow> tamperedPayload = List.of(
                                new AuditRow(1L, 7L, "admin@demo.local", "CREATE",
                                                "service_price", 10L,
                                                "{\"facilityId\":41,\"priceLow\":100}",
                                                AuditService.GENESIS_HASH, h1, OffsetDateTime.now()),
                                new AuditRow(2L, 7L, "admin@demo.local", "UPDATE",
                                                "service_price", 10L, p2,
                                                h1, h2, OffsetDateTime.now()));

                assertThat(AuditService.isChainValid(tamperedPayload)).isFalse();

                List<AuditRow> brokenPrev = List.of(
                                new AuditRow(1L, 7L, "admin@demo.local", "CREATE",
                                                "service_price", 10L, p1,
                                                AuditService.GENESIS_HASH, h1, OffsetDateTime.now()),
                                new AuditRow(2L, 7L, "admin@demo.local", "UPDATE",
                                                "service_price", 10L, p2,
                                                "f".repeat(64), h2, OffsetDateTime.now()));

                assertThat(AuditService.isChainValid(brokenPrev)).isFalse();
        }

        @Test
        @SuppressWarnings("unchecked")
        void recordChainsOntoLatestHashAndLocksChain() {
                JdbcTemplate db = mock(JdbcTemplate.class);
                String prevHash = "a".repeat(64);

                when(db.query(anyString(), any(RowMapper.class)))
                                .thenReturn(List.of(prevHash));

                AuditService service = new AuditService(db);
                Map<String, Object> payload = Map.of("facilityId", 41L, "priceLow", 6000L);

                service.record(7L, "CREATE", "service_price", 912L, payload);

                verify(db).queryForObject(anyString(), any(Class.class), any());

                ArgumentCaptor<String> prevCaptor = ArgumentCaptor.forClass(String.class);
                ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);

                verify(db).update(
                                anyString(), any(), any(), any(), any(), any(),
                                prevCaptor.capture(), hashCaptor.capture());

                assertThat(prevCaptor.getValue()).isEqualTo(prevHash);

                String expected = AuditService.computeHash(
                                prevHash,
                                "CREATE",
                                "service_price",
                                912L,
                                AuditService.canonicalizeMap(payload));

                assertThat(hashCaptor.getValue()).isEqualTo(expected);
        }

        @Test
        @SuppressWarnings("unchecked")
        void listForAdminStrictlyScopesToAssignedFacility() {
                JdbcTemplate db = mock(JdbcTemplate.class);

                when(db.query(
                                anyString(),
                                any(RowMapper.class),
                                eq(41L),
                                eq("41"),
                                eq(200)))
                                .thenReturn(List.of());

                AuditService service = new AuditService(db);

                AuditResponse response = service.listForAdmin(41L, false);

                assertThat(response.chainValid()).isNull();
                assertThat(response.items()).isEmpty();

                ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);

                verify(db).query(
                                sqlCaptor.capture(),
                                any(RowMapper.class),
                                eq(41L),
                                eq("41"),
                                eq(200));

                assertThat(sqlCaptor.getValue())
                                .contains("al.entity_id = ?")
                                .contains("al.payload->>'facilityId' = ?")
                                .doesNotContain("OR al.user_id = ?");
        }

        @Test
        @SuppressWarnings("unchecked")
        void verifyChainPaginatesInBoundedBatchesOverLargeDataset() {
                List<AuditRow> dataset = buildValidChain(1250);
                JdbcTemplate db = mock(JdbcTemplate.class);

                when(db.query(anyString(), any(RowMapper.class), anyLong(), anyInt()))
                                .thenAnswer(invocation -> {
                                        long afterId = invocation.getArgument(2);
                                        int limit = invocation.getArgument(3);

                                        return dataset.stream()
                                                        .filter(row -> row.id() > afterId)
                                                        .limit(limit)
                                                        .toList();
                                });

                AuditService service = new AuditService(db);

                assertThat(service.verifyChain(250)).isTrue();

                verify(db, org.mockito.Mockito.times(6))
                                .query(anyString(), any(RowMapper.class), anyLong(), anyInt());
        }

        @Test
        @SuppressWarnings("unchecked")
        void verifyChainDetectsTamperedRowInLaterBatch() {
                List<AuditRow> dataset = new ArrayList<>(buildValidChain(7));

                AuditRow bad = dataset.get(5);

                dataset.set(5, new AuditRow(
                                bad.id(),
                                bad.userId(),
                                bad.userEmail(),
                                bad.action(),
                                bad.entity(),
                                bad.entityId(),
                                "{\"facilityId\":41,\"priceLow\":99999}",
                                bad.prevHash(),
                                bad.hash(),
                                bad.createdAt()));

                JdbcTemplate db = mock(JdbcTemplate.class);

                when(db.query(anyString(), any(RowMapper.class), anyLong(), anyInt()))
                                .thenAnswer(invocation -> {
                                        long afterId = invocation.getArgument(2);
                                        int limit = invocation.getArgument(3);

                                        return dataset.stream()
                                                        .filter(row -> row.id() > afterId)
                                                        .limit(limit)
                                                        .toList();
                                });

                AuditService service = new AuditService(db);

                assertThat(service.verifyChain(2)).isFalse();
        }

        @Test
        void verifyChainRejectsNonPositiveBatchSize() {
                AuditService service = new AuditService(mock(JdbcTemplate.class));

                assertThatThrownBy(() -> service.verifyChain(0))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessage("batchSize must be positive");

                assertThatThrownBy(() -> service.verifyChain(-1))
                                .isInstanceOf(IllegalArgumentException.class)
                                .hasMessage("batchSize must be positive");
        }

        private static List<AuditRow> buildValidChain(int count) {
                List<AuditRow> rows = new ArrayList<>(count);

                String prev = AuditService.GENESIS_HASH;
                OffsetDateTime now = OffsetDateTime.now();

                for (int i = 1; i <= count; i++) {
                        String payload = AuditService.canonicalizeMap(
                                        Map.of("facilityId", 41, "priceLow", 1000 + i));

                        String hash = AuditService.computeHash(
                                        prev,
                                        "UPDATE",
                                        "service_price",
                                        i,
                                        payload);

                        rows.add(new AuditRow(
                                        (long) i,
                                        7L,
                                        null,
                                        "UPDATE",
                                        "service_price",
                                        (long) i,
                                        payload,
                                        prev,
                                        hash,
                                        now));

                        prev = hash;
                }

                return rows;
        }
}
