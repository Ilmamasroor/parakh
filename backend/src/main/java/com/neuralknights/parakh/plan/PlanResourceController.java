
package com.neuralknights.parakh.plan;

import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    private static ApiException notFound(String message, String field) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message, field);
    }

    // PLAN ITEMS

    @PostMapping("/plans/{id}/items")
    public ResponseEntity<?> addItem(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        if (!ownsPlan(id, user.id())) throw notFound("Plan not found", "id");

        Map<String, Object> input = PlanInputParser.requireBody(body);
        String title = PlanInputParser.requireNonBlankString(input, "title");
        LocalDate dueDate = PlanInputParser.optionalLocalDate(input, "dueDate");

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

        if (!ownsPlan(id, user.id())) throw notFound("Plan not found", "id");

        Map<String, Object> input = PlanInputParser.requireBody(body);
        String title = PlanInputParser.optionalNonBlankStringWhenPresent(input, "title");
        Boolean done = PlanInputParser.optionalBoolean(input, "done");
        LocalDate dueDate = PlanInputParser.optionalLocalDate(input, "dueDate");

        int updated = jdbc.update("""
                UPDATE plan_items
                SET title = COALESCE(?, title),
                    done = COALESCE(?, done),
                    due_date = COALESCE(?, due_date)
                WHERE id = ? AND plan_id = ?
                """, title, done, dueDate, itemId, id);

        if (updated == 0) throw notFound("Plan item not found", "itemId");

        return ResponseEntity.ok(Map.of("message", "Item updated"));
    }

    @DeleteMapping("/plans/{id}/items/{itemId}")
    public ResponseEntity<?> deleteItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @AuthenticationPrincipal AuthenticatedUser user) {

        if (!ownsPlan(id, user.id())) throw notFound("Plan not found", "id");

        int deleted = jdbc.update(
                "DELETE FROM plan_items WHERE id=? AND plan_id=?",
                itemId, id);

        if (deleted == 0) throw notFound("Plan item not found", "itemId");
        return ResponseEntity.noContent().build();
    }

    // EXPENSES

    @PostMapping("/plans/{id}/expenses")
    public ResponseEntity<?> addExpense(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        if (!ownsPlan(id, user.id())) throw notFound("Plan not found", "id");

        Map<String, Object> input = PlanInputParser.requireBody(body);
        String category = PlanInputParser.requireNonBlankString(input, "category").toUpperCase(Locale.ROOT);
        if (!CATEGORIES.contains(category)) {
            throw PlanInputParser.badRequest("Invalid expense category", "category");
        }

        long amount = PlanInputParser.requireLong(input, "amount");
        if (amount <= 0) {
            throw PlanInputParser.badRequest("amount must be positive", "amount");
        }

        LocalDate spentOn = PlanInputParser.requireLocalDate(input, "spentOn");
        String note = PlanInputParser.optionalString(input, "note");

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

        if (!ownsPlan(id, user.id())) throw notFound("Plan not found", "id");

        int deleted = jdbc.update(
                "DELETE FROM expenses WHERE id=? AND plan_id=?",
                expenseId, id);

        if (deleted == 0) throw notFound("Expense not found", "expenseId");
        return ResponseEntity.noContent().build();
    }

    // REMINDERS

    @PostMapping("/plans/{id}/reminders")
    public ResponseEntity<?> addReminder(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody Map<String, Object> body) {

        if (!ownsPlan(id, user.id())) throw notFound("Plan not found", "id");

        Map<String, Object> input = PlanInputParser.requireBody(body);
        String title = PlanInputParser.requireNonBlankString(input, "title");
        OffsetDateTime remindAt = PlanInputParser.requireOffsetDateTime(input, "remindAt");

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

        if (!ownsPlan(id, user.id())) throw notFound("Plan not found", "id");

        Map<String, Object> input = PlanInputParser.requireBody(body);
        String title = PlanInputParser.optionalNonBlankStringWhenPresent(input, "title");
        Boolean done = PlanInputParser.optionalBoolean(input, "done");
        OffsetDateTime remindAt = PlanInputParser.optionalOffsetDateTime(input, "remindAt");

        int updated = jdbc.update("""
                UPDATE reminders
                SET title = COALESCE(?, title),
                    done = COALESCE(?, done),
                    remind_at = COALESCE(?, remind_at)
                WHERE id = ? AND plan_id = ?
                """, title, done, remindAt, reminderId, id);

        if (updated == 0) throw notFound("Reminder not found", "reminderId");
        return ResponseEntity.ok(Map.of("message", "Reminder updated"));
    }

    @DeleteMapping("/plans/{id}/reminders/{reminderId}")
    public ResponseEntity<?> deleteReminder(
            @PathVariable Long id,
            @PathVariable Long reminderId,
            @AuthenticationPrincipal AuthenticatedUser user) {

        if (!ownsPlan(id, user.id())) throw notFound("Plan not found", "id");

        int deleted = jdbc.update(
                "DELETE FROM reminders WHERE id=? AND plan_id=?",
                reminderId, id);

        if (deleted == 0) throw notFound("Reminder not found", "reminderId");
        return ResponseEntity.noContent().build();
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

