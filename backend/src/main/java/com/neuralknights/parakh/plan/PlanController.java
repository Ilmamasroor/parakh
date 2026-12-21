
package com.neuralknights.parakh.plan;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;

@RestController
@RequestMapping("/api/v1/plans")
public class PlanController {

    private final JdbcTemplate jdbc;

    public PlanController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostMapping
    public ResponseEntity<?> createPlan(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        String title = null;
        if (body.containsKey("title")) {
            Object suppliedTitle = body.get("title");
            if (!(suppliedTitle instanceof String) || ((String) suppliedTitle).isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "VALIDATION_ERROR", "title cannot be blank", "title");
            }
            title = ((String) suppliedTitle).trim();
        }

        if (title == null || title.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR", "title is required", "title");
        }

        Long estimateId = body.get("estimateId") == null
                ? null : ((Number) body.get("estimateId")).longValue();

        if (estimateId != null) {
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM estimates
                    WHERE id = ? AND (user_id IS NULL OR user_id = ?)
                    """, Integer.class, estimateId, user.id());

            if (count == null || count == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND,
                        "NOT_FOUND", "Estimate not found", "estimateId");
            }
        }

        Long budget = body.get("budget") == null
                ? null : ((Number) body.get("budget")).longValue();

        Long id = jdbc.queryForObject("""
                INSERT INTO plans (user_id, title, estimate_id, budget_inr)
                VALUES (?, ?, ?, ?)
                RETURNING id
                """, Long.class, user.id(), title, estimateId, budget);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(getPlan(id, user.id()));
    }

    @GetMapping
    public List<Map<String, Object>> getPlans(
            @AuthenticationPrincipal AuthenticatedUser user) {

        return jdbc.queryForList("""
                SELECT p.id, p.title, p.budget_inr AS budget,
                       p.estimate_id AS "estimateId",
                       COALESCE(SUM(e.amount_inr), 0) AS spent
                FROM plans p
                LEFT JOIN expenses e ON e.plan_id = p.id
                WHERE p.user_id = ?
                GROUP BY p.id
                ORDER BY p.created_at DESC
                """, user.id());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getPlanById(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user) {

        if (!planExists(id, user.id())) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(getPlan(id, user.id()));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<?> updatePlan(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        if (!planExists(id, user.id())) {
            return ResponseEntity.notFound().build();
        }

        String title = null;
        if (body.containsKey("title")) {
            Object suppliedTitle = body.get("title");
            if (!(suppliedTitle instanceof String) || ((String) suppliedTitle).isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "VALIDATION_ERROR", "title cannot be blank", "title");
            }
            title = ((String) suppliedTitle).trim();
        }

        Long budget = body.get("budget") == null
                ? null : ((Number) body.get("budget")).longValue();

        jdbc.update("""
                UPDATE plans
                SET title = COALESCE(?, title),
                    budget_inr = COALESCE(?, budget_inr)
                WHERE id = ? AND user_id = ?
                """, title, budget, id, user.id());

        return ResponseEntity.ok(getPlan(id, user.id()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deletePlan(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user) {

        int deleted = jdbc.update(
                "DELETE FROM plans WHERE id = ? AND user_id = ?",
                id, user.id());

        if (deleted == 0) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.noContent().build();
    }

    private boolean planExists(Long id, Long userId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM plans
                WHERE id = ? AND user_id = ?
                """, Integer.class, id, userId);

        return count != null && count > 0;
    }

    private Map<String, Object> getPlan(Long id, Long userId) {
        Map<String, Object> plan = jdbc.queryForMap("""
                SELECT p.id, p.title,
                       p.budget_inr AS budget,
                       p.estimate_id AS "estimateId",
                       COALESCE((
                           SELECT SUM(e.amount_inr)
                           FROM expenses e WHERE e.plan_id = p.id
                       ), 0) AS spent
                FROM plans p
                WHERE p.id = ? AND p.user_id = ?
                """, id, userId);

        plan.put("items", jdbc.queryForList("""
                SELECT id, title, due_date AS "dueDate", done
                FROM plan_items WHERE plan_id = ?
                ORDER BY id
                """, id));

        plan.put("expenses", jdbc.queryForList("""
                SELECT id, category, amount_inr AS amount,
                       spent_on AS "spentOn", note
                FROM expenses WHERE plan_id = ?
                ORDER BY spent_on DESC
                """, id));

        plan.put("reminders", jdbc.queryForList("""
                SELECT id, title, remind_at AS "remindAt", done
                FROM reminders WHERE plan_id = ?
                ORDER BY remind_at
                """, id));

        return plan;
    }
}
