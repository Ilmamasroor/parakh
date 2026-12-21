package com.neuralknights.parakh.plan;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class PlanResourceController {

    private final JdbcTemplate jdbc;

    private static final Set<String> CATEGORIES = Set.of(
            "TREATMENT", "MEDICINE", "TEST",
            "TRAVEL", "STAY", "OTHER"
    );

    public PlanResourceController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private boolean ownsPlan(Long planId, Long userId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM plans WHERE id=? AND user_id=?",
                Integer.class, planId, userId);
        return count != null && count > 0;
    }

    private ResponseEntity<?> notFound() {
        return ResponseEntity.notFound().build();
    }

    // PLAN ITEMS

    @PostMapping("/plans/{id}/items")
    public ResponseEntity<?> addItem(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        if (!ownsPlan(id, user.id())) return notFound();

        String title = (String) body.get("title");
        if (title == null || title.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR", "title is required", "title");
        }

        LocalDate dueDate = body.get("dueDate") == null
                ? null : LocalDate.parse(body.get("dueDate").toString());

        Long itemId = jdbc.queryForObject("""
                INSERT INTO plan_items (plan_id, title, due_date)
                VALUES (?, ?, ?) RETURNING id
                """, Long.class, id, title, dueDate);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("id", itemId, "title", title,
                        "dueDate", dueDate == null ? "" : dueDate.toString(),
                        "done", false));
    }

    @PatchMapping("/plans/{id}/items/{itemId}")
    public ResponseEntity<?> updateItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        if (!ownsPlan(id, user.id())) return notFound();

        String title = (String) body.get("title");
        Boolean done = body.get("done") == null
                ? null : Boolean.valueOf(body.get("done").toString());

        LocalDate dueDate = body.get("dueDate") == null
                ? null : LocalDate.parse(body.get("dueDate").toString());

        int updated = jdbc.update("""
                UPDATE plan_items
                SET title = COALESCE(?, title),
                    done = COALESCE(?, done),
                    due_date = COALESCE(?, due_date)
                WHERE id = ? AND plan_id = ?
                """, title, done, dueDate, itemId, id);

        if (updated == 0) return notFound();

        return ResponseEntity.ok(Map.of("message", "Item updated"));
    }

    @DeleteMapping("/plans/{id}/items/{itemId}")
    public ResponseEntity<?> deleteItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @AuthenticationPrincipal AuthenticatedUser user) {

        if (!ownsPlan(id, user.id())) return notFound();

        int deleted = jdbc.update(
                "DELETE FROM plan_items WHERE id=? AND plan_id=?",
                itemId, id);

        return deleted == 0 ? notFound()
                : ResponseEntity.noContent().build();
    }

    // EXPENSES

    @PostMapping("/plans/{id}/expenses")
    public ResponseEntity<?> addExpense(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        if (!ownsPlan(id, user.id())) return notFound();

        String category = String.valueOf(body.get("category"));
        if (!CATEGORIES.contains(category)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR", "Invalid expense category", "category");
        }

        if (body.get("amount") == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR", "amount is required", "amount");
        }

        if (body.get("spentOn") == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR", "spentOn is required", "spentOn");
        }

        long amount = Long.parseLong(body.get("amount").toString());
        if (amount <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR", "amount must be positive", "amount");
        }

        LocalDate spentOn = LocalDate.parse(body.get("spentOn").toString());
        String note = body.get("note") == null
                ? null : body.get("note").toString();

        Long expenseId = jdbc.queryForObject("""
                INSERT INTO expenses
                (plan_id, category, amount_inr, spent_on, note)
                VALUES (?, ?, ?, ?, ?) RETURNING id
                """, Long.class, id, category, amount, spentOn, note);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("id", expenseId, "category", category,
                        "amount", amount, "spentOn", spentOn.toString()));
    }

    @DeleteMapping("/plans/{id}/expenses/{expenseId}")
    public ResponseEntity<?> deleteExpense(
            @PathVariable Long id,
            @PathVariable Long expenseId,
            @AuthenticationPrincipal AuthenticatedUser user) {

        if (!ownsPlan(id, user.id())) return notFound();

        int deleted = jdbc.update(
                "DELETE FROM expenses WHERE id=? AND plan_id=?",
                expenseId, id);

        return deleted == 0 ? notFound()
                : ResponseEntity.noContent().build();
    }

    // REMINDERS

    @PostMapping("/plans/{id}/reminders")
    public ResponseEntity<?> addReminder(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        if (!ownsPlan(id, user.id())) return notFound();

        String title = (String) body.get("title");
        if (title == null || title.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR", "title is required", "title");
        }

        if (body.get("remindAt") == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR", "remindAt is required", "remindAt");
        }

        OffsetDateTime remindAt =
                OffsetDateTime.parse(body.get("remindAt").toString());

        Long reminderId = jdbc.queryForObject("""
                INSERT INTO reminders (plan_id, title, remind_at)
                VALUES (?, ?, ?) RETURNING id
                """, Long.class, id, title, remindAt);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("id", reminderId, "title", title,
                        "remindAt", remindAt.toString(), "done", false));
    }

    @PatchMapping("/plans/{id}/reminders/{reminderId}")
    public ResponseEntity<?> updateReminder(
            @PathVariable Long id,
            @PathVariable Long reminderId,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        if (!ownsPlan(id, user.id())) return notFound();

        String title = (String) body.get("title");
        Boolean done = body.get("done") == null
                ? null : Boolean.valueOf(body.get("done").toString());

        OffsetDateTime remindAt = body.get("remindAt") == null
                ? null : OffsetDateTime.parse(body.get("remindAt").toString());

        int updated = jdbc.update("""
                UPDATE reminders
                SET title = COALESCE(?, title),
                    done = COALESCE(?, done),
                    remind_at = COALESCE(?, remind_at)
                WHERE id = ? AND plan_id = ?
                """, title, done, remindAt, reminderId, id);

        return updated == 0 ? notFound()
                : ResponseEntity.ok(Map.of("message", "Reminder updated"));
    }

    @DeleteMapping("/plans/{id}/reminders/{reminderId}")
    public ResponseEntity<?> deleteReminder(
            @PathVariable Long id,
            @PathVariable Long reminderId,
            @AuthenticationPrincipal AuthenticatedUser user) {

        if (!ownsPlan(id, user.id())) return notFound();

        int deleted = jdbc.update(
                "DELETE FROM reminders WHERE id=? AND plan_id=?",
                reminderId, id);

        return deleted == 0 ? notFound()
                : ResponseEntity.noContent().build();
    }

    @GetMapping("/reminders/upcoming")
    public List<Map<String, Object>> upcomingReminders(
            @AuthenticationPrincipal AuthenticatedUser user) {

        return jdbc.queryForList("""
                SELECT r.id, r.title, r.remind_at AS "remindAt",
                       r.done, r.plan_id AS "planId"
                FROM reminders r
                JOIN plans p ON p.id = r.plan_id
                WHERE p.user_id = ? AND r.done = false
                ORDER BY r.remind_at ASC
                LIMIT 5
                """, user.id());
    }
}
