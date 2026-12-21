package com.neuralknights.parakh.billcheck;

import com.neuralknights.parakh.assistant.LlmService;
import com.neuralknights.parakh.billcheck.BillCheckDtos.*;
import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;
import com.neuralknights.parakh.estimate.EstimateRepository;
import com.neuralknights.parakh.estimate.EstimateRepository.Range;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bill check: OCR runs in the browser; here each line is mapped to a catalog code (LLM, keyword
 * fallback), then compared with the usual range. The range is the hospital's own listed price when we
 * have it, otherwise the 10th-90th percentile for that hospital type, otherwise CGHS × a type multiplier.
 */
@Service
public class BillCheckService {

    record Proc(long id, String code, String nameEn, String nameHi) {}

    private final JdbcTemplate db;
    private final LlmService llm;
    private final EstimateRepository prices;

    public BillCheckService(JdbcTemplate db, LlmService llm, EstimateRepository prices) {
        this.db = db;
        this.llm = llm;
        this.prices = prices;
    }

    @Transactional
    public BillCheckResponse check(BillCheckRequest req, AuthenticatedUser user, boolean hindi) {
        String category = req.hospitalCategory();
        if (req.facilityId() != null) {
            var f = prices.facility(req.facilityId()).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                    "NOT_FOUND", "Unknown facility " + req.facilityId(), "facilityId"));
            category = f.category();
        }
        if (category == null) category = "PRIVATE_STANDARD";

        Map<String, Proc> catalog = catalog();
        List<String> codes = mapLines(req.items(), catalog);
        boolean fallback = codes == null;
        if (fallback) codes = keywordCodes(req.items(), catalog);

        List<LineOut> out = new ArrayList<>();
        int fair = 0, high = 0, veryHigh = 0, unknown = 0;
        long extra = 0, total = 0;
        for (int i = 0; i < req.items().size(); i++) {
            LineIn line = req.items().get(i);
            total += line.amount();
            Proc p = codes.get(i) == null ? null : catalog.get(codes.get(i));
            Range r = p == null ? null : benchmark(p, req.facilityId(), category);
            Long bLow = r == null ? null : r.low(), bHigh = r == null ? null : r.high();
            String status = BillRules.status(line.amount(), bHigh);
            switch (status) {
                case "FAIR" -> fair++;
                case "HIGH" -> high++;
                case "VERY_HIGH" -> veryHigh++;
                default -> unknown++;
            }
            if (bHigh != null && line.amount() > bHigh) extra += line.amount() - bHigh;
            String name = p == null ? null : (hindi ? p.nameHi() : p.nameEn());
            out.add(new LineOut(line.text(), line.amount(), p == null ? null : p.code(), name, bLow, bHigh, status,
                    BillRules.question(status, name, line.amount(), bHigh, hindi)));
        }

        long id = save(user, req.facilityId(), category, total, out, catalog);
        String note = hindi ? "तुलना नमूना (सिंथेटिक) कीमतों और CGHS दरों से है। ज़्यादा राशि का मतलब गलती नहीं; अस्पताल से पूछें।"
                : "Compared with sample (synthetic) prices and CGHS rates. Higher doesn't mean wrong; ask the hospital.";
        return new BillCheckResponse(id, category, total, fallback, out, new Summary(fair, high, veryHigh, unknown, extra), note);
    }

    public BillCheckResponse get(long id, AuthenticatedUser user, boolean hindi) {
        var head = db.query("SELECT user_id, hospital_category, total_billed_inr FROM bill_checks WHERE id = ?",
                (rs, n) -> new Object[] {rs.getObject(1, Long.class), rs.getString(2), rs.getLong(3)}, id);
        if (head.isEmpty() || user == null || !Objects.equals(head.get(0)[0], user.id())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Bill check not found");
        }
        String category = (String) head.get(0)[1];
        List<LineOut> lines = db.query("""
                SELECT i.line_text, i.amount_inr, p.code, p.name_en, p.name_hi, i.benchmark_low_inr, i.benchmark_high_inr, i.status
                FROM bill_check_items i LEFT JOIN procedures p ON p.id = i.procedure_id
                WHERE i.bill_check_id = ? ORDER BY i.id""", (rs, n) -> {
            String name = rs.getString(hindi ? 5 : 4);
            Long bHigh = rs.getObject(7, Long.class);
            String status = rs.getString(8);
            return new LineOut(rs.getString(1), rs.getLong(2), rs.getString(3), name, rs.getObject(6, Long.class),
                    bHigh, status, BillRules.question(status, name, rs.getLong(2), bHigh, hindi));
        }, id);
        int fair = 0, high = 0, veryHigh = 0, unknown = 0;
        long extra = 0;
        for (LineOut l : lines) {
            switch (l.status()) {
                case "FAIR" -> fair++;
                case "HIGH" -> high++;
                case "VERY_HIGH" -> veryHigh++;
                default -> unknown++;
            }
            if (l.benchmarkHigh() != null && l.amount() > l.benchmarkHigh()) extra += l.amount() - l.benchmarkHigh();
        }
        return new BillCheckResponse(id, category, (Long) head.get(0)[2], false, lines,
                new Summary(fair, high, veryHigh, unknown, extra), null);
    }

    private Range benchmark(Proc p, Long facilityId, String category) {
        if (facilityId != null) {
            var own = prices.facilityPrice(facilityId, p.id(), "NA");
            if (own.isPresent()) return own.get();
        }
        var market = prices.marketRange(p.id(), category, null);
        if (market.isPresent()) return market.get();
        var cghs = prices.benchmarks(p.id()).stream().filter(b -> b.scheme().equals("CGHS")).findFirst();
        if (cghs.isEmpty()) return null;
        long base = cghs.get().rate();
        double mult = switch (category) {
            case "GOVT" -> 1.0;
            case "TRUST" -> 1.6;
            case "PRIVATE_PREMIUM" -> 4.0;
            default -> 2.5;
        };
        return new Range(base, Math.round(base * (1 + mult) / 2), Math.round(base * mult), 0);
    }

    private Map<String, Proc> catalog() {
        Map<String, Proc> m = new LinkedHashMap<>();
        db.query("SELECT id, code, name_en, name_hi FROM procedures ORDER BY code", rs -> {
            m.put(rs.getString(2), new Proc(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)));
        });
        return m;
    }

    /** LLM mapping; returns null when the LLM is unavailable so the caller marks the response as fallback. */
    private List<String> mapLines(List<LineIn> lines, Map<String, Proc> catalog) {
        StringBuilder cat = new StringBuilder();
        catalog.values().forEach(p -> cat.append(p.code()).append(": ").append(p.nameEn()).append('\n'));
        StringBuilder bill = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) bill.append(i).append(": ").append(lines.get(i).text()).append('\n');
        String system = """
                You map hospital bill lines to a fixed catalog of medical services.
                For each bill line, return the catalog code it clearly refers to, or null if none fits
                (room charges, pharmacy, consumables, nursing, registration and similar lines are null).
                Use only codes from the catalog. Do not guess. Return every line index once.
                Return JSON exactly like: {"lines": [{"index": 0, "code": "MRI_KNEE"}, {"index": 1, "code": null}]}""";
        String user = "Catalog:\n" + cat + "\nBill lines:\n" + bill;
        LlmMapping mapping = llm.ask(system, user, LlmMapping.class);
        if (mapping == null || mapping.lines() == null) return null;
        List<String> out = new ArrayList<>();
        Map<Integer, String> byIndex = new HashMap<>();
        for (LlmLine l : mapping.lines()) {
            if (l != null && l.code() != null && catalog.containsKey(l.code().trim().toUpperCase())) {
                byIndex.put(l.index(), l.code().trim().toUpperCase());
            }
        }
        for (int i = 0; i < lines.size(); i++) out.add(byIndex.get(i));
        return out;
    }

    private List<String> keywordCodes(List<LineIn> lines, Map<String, Proc> catalog) {
        Map<String, List<String>> kw = keywords(catalog);
        List<String> out = new ArrayList<>();
        for (LineIn l : lines) out.add(BillRules.keywordMatch(l.text(), kw));
        return out;
    }

    /** Names from the catalog plus common bill wording. */
    static Map<String, List<String>> keywords(Map<String, Proc> catalog) {
        Map<String, List<String>> kw = new HashMap<>();
        catalog.values().forEach(p -> {
            List<String> list = new ArrayList<>();
            list.add(p.nameEn().replaceAll("[^\\p{L}\\p{N}]+", " ").trim());
            list.add(p.code().replace('_', ' '));
            kw.put(p.code(), list);
        });
        Map<String, List<String>> extra = Map.ofEntries(
                Map.entry("MRI_KNEE", List.of("mri knee", "knee mri")),
                Map.entry("MRI_BRAIN", List.of("mri brain", "brain mri", "mri head")),
                Map.entry("CT_HEAD", List.of("ct head", "ct brain", "ct scan head")),
                Map.entry("XRAY_CHEST", List.of("chest x ray", "x ray chest", "chest xray", "cxr")),
                Map.entry("XRAY_KNEE", List.of("knee x ray", "x ray knee", "knee xray")),
                Map.entry("USG_ABDOMEN", List.of("usg abdomen", "ultrasound abdomen", "sonography")),
                Map.entry("CBC", List.of("cbc", "complete blood count", "hemogram")),
                Map.entry("LFT", List.of("lft", "liver function")),
                Map.entry("KFT", List.of("kft", "rft", "kidney function", "renal function")),
                Map.entry("LIPID", List.of("lipid", "lipid profile")),
                Map.entry("HBA1C", List.of("hba1c", "glycated")),
                Map.entry("ECG", List.of("ecg", "ekg")),
                Map.entry("ECHO", List.of("echo", "2d echo", "echocardiography")),
                Map.entry("C_SECTION", List.of("lscs", "caesarean", "cesarean", "c section")),
                Map.entry("KNEE_REPLACEMENT", List.of("tkr", "knee replacement", "total knee")),
                Map.entry("GALLBLADDER_LAP", List.of("lap chole", "cholecystectomy")),
                Map.entry("ANGIOPLASTY", List.of("ptca", "angioplasty", "stent")),
                Map.entry("ANGIOGRAPHY", List.of("cag", "angiography")),
                Map.entry("DIALYSIS_SESSION", List.of("dialysis", "haemodialysis", "hemodialysis")));
        extra.forEach((code, words) -> {
            if (kw.containsKey(code)) kw.get(code).addAll(words);
        });
        return kw;
    }

    private long save(AuthenticatedUser user, Long facilityId, String category, long total, List<LineOut> lines,
                      Map<String, Proc> catalog) {
        var keys = new GeneratedKeyHolder();
        db.update(con -> {
            var ps = con.prepareStatement("INSERT INTO bill_checks (user_id, facility_id, hospital_category, total_billed_inr) "
                    + "VALUES (?, ?, ?, ?)", new String[] {"id"});
            ps.setObject(1, user == null ? null : user.id());
            ps.setObject(2, facilityId);
            ps.setString(3, category);
            ps.setLong(4, total);
            return ps;
        }, keys);
        long id = keys.getKey().longValue();
        for (LineOut l : lines) {
            Long procId = l.matchedCode() == null ? null : catalog.get(l.matchedCode()).id();
            db.update("""
                    INSERT INTO bill_check_items (bill_check_id, line_text, amount_inr, procedure_id,
                                                  benchmark_low_inr, benchmark_high_inr, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?)""", id, l.text(), l.amount(), procId, l.benchmarkLow(),
                    l.benchmarkHigh(), l.status());
        }
        return id;
    }
}
