package com.neuralknights.parakh.estimate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;
import com.neuralknights.parakh.estimate.EstimateDtos.*;
import com.neuralknights.parakh.estimate.EstimateRepository.*;
import com.neuralknights.parakh.ml.CostModelService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Cost estimate: the facility's own prices when a facility is chosen, otherwise Fatima's model
 * (method ML), otherwise statistics over all hospital price rows (STATISTICAL), otherwise the
 * government benchmark ± 25% (fallback). Numbers come from data, never from the LLM.
 */
@Service
public class EstimateService {

    private final EstimateRepository repo;
    private final CostModelService model;
    private final ObjectMapper json;

    public EstimateService(EstimateRepository repo, CostModelService model, ObjectMapper json) {
        this.repo = repo;
        this.model = model;
        this.json = json;
    }

    record Priced(long low, long mid, long high, String confidence, String method, boolean fallback) {}

    public EstimateResponse estimate(EstimateRequest req, AuthenticatedUser user, boolean hindi) {
        ProcedureRow proc = repo.procedure(req.procedureCode().trim().toUpperCase())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Unknown procedure code " + req.procedureCode(), "procedureCode"));

        FacilityRow facility = null;
        if (req.facilityId() != null) {
            facility = repo.facility(req.facilityId()).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                    "NOT_FOUND", "Unknown facility " + req.facilityId(), "facilityId"));
        }
        String city = facility != null ? facility.city() : (req.city() == null || req.city().isBlank() ? "Bhopal" : req.city().trim());
        int tier = Places.tier(city);
        String category = facility != null ? facility.category()
                : (req.hospitalCategory() == null ? "PRIVATE_STANDARD" : req.hospitalCategory());
        boolean admitted = proc.typicalStayDays() > 0 || (req.stayDays() != null && req.stayDays() > 0);
        String room = roomFor(admitted, req.roomCategory());
        int stayDays = req.stayDays() != null ? req.stayDays() : proc.typicalStayDays();

        List<String> notes = new ArrayList<>();
        Priced p = price(proc, facility, category, tier, room, notes, hindi);

        // The model and price rows assume the procedure's typical stay; adjust by the room rate for other stays.
        int extraDays = admitted ? stayDays - proc.typicalStayDays() : 0;
        long dayRate = roomDayRate(category, room);
        if (extraDays != 0) {
            long delta = extraDays * dayRate;
            p = new Priced(Math.max(0, p.low() + delta), Math.max(0, p.mid() + delta), Math.max(0, p.high() + delta),
                    p.confidence(), p.method(), p.fallback());
            notes.add(hindi ? "ठहराव " + stayDays + " दिन के अनुसार कमरे का खर्च जोड़ा/घटाया गया है।"
                    : "Room cost adjusted for a " + stayDays + "-day stay.");
        }
        if (p.low() > p.mid() || p.mid() > p.high()) {
            long[] s = {p.low(), p.mid(), p.high()};
            java.util.Arrays.sort(s);
            p = new Priced(s[0], s[1], s[2], p.confidence(), p.method(), p.fallback());
        }

        notes.add(hindi ? "कीमतें नमूना (सिंथेटिक) अस्पताल डेटा पर आधारित हैं; अस्पताल से पुष्टि करें।"
                : "Prices are based on sample (synthetic) hospital data; confirm with the hospital.");

        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put("city", city);
        long id = repo.insert(user == null ? null : user.id(), proc.id(), facility == null ? null : facility.id(), tier,
                category, room, stayDays, p.low(), p.mid(), p.high(), p.confidence(), p.method(), toJson(inputs));

        List<Source> sources = sources(proc.id(), p.method(), facility != null);
        Cost cost = new Cost(p.low(), p.mid(), p.high(), p.confidence(), p.method(),
                hindi ? "अनुमानित लागत" : "Indicative estimate", sources);
        return new EstimateResponse(id, new ProcedureRef(proc.code(), hindi ? proc.nameHi() : proc.nameEn()), tier,
                category, room, stayDays, cost, items(proc, p, stayDays, admitted, dayRate, hindi), notes, p.fallback());
    }

    private Priced price(ProcedureRow proc, FacilityRow facility, String category, int tier, String room,
                         List<String> notes, boolean hindi) {
        if (facility != null) {
            var own = repo.facilityPrice(facility.id(), proc.id(), room);
            if (own.isPresent()) {
                Range r = own.get();
                return new Priced(r.low(), r.mid(), r.high(), "HIGH", "STATISTICAL", false);
            }
            notes.add(hindi ? "इस अस्पताल की कीमत उपलब्ध नहीं; इसी श्रेणी के अस्पतालों से अनुमान।"
                    : "This hospital has no price for this service; estimated from similar hospitals.");
        }
        var predicted = model.predict(proc.code(), category, tier, room).filter(EstimateService::plausible);
        if (predicted.isPresent()) {
            var q = predicted.get();
            String confidence = modelConfidence(q.low(), q.mid(), q.high(), tier, category);
            if (tier == 1) {
                notes.add(hindi ? "हमारे डेटा में महानगर (टियर 1) के अस्पताल नहीं हैं; यह अनुमान बढ़ाकर निकाला गया है।"
                        : "Our data has no metro (tier 1) hospitals, so this estimate is extrapolated.");
            }
            if (category.equals("TRUST") || category.equals("PRIVATE_PREMIUM")) {
                notes.add(hindi ? "इस श्रेणी के बहुत कम अस्पताल हमारे डेटा में हैं; सीमा कम भरोसेमंद है।"
                        : "Few hospitals of this type are in our data, so the range is less certain.");
            }
            return new Priced(q.low(), q.mid(), q.high(), confidence, "ML", false);
        }
        var market = repo.marketRange(proc.id(), category, room)
                .or(() -> repo.marketRange(proc.id(), category, null))
                .or(() -> repo.marketRange(proc.id(), null, null));
        if (market.isPresent()) {
            Range r = market.get();
            return new Priced(r.low(), r.mid(), r.high(), r.rows() >= 10 ? "MEDIUM" : "LOW", "STATISTICAL", false);
        }
        var bench = repo.benchmarks(proc.id());
        if (!bench.isEmpty()) {
            long mid = Math.round(categoryMultiplier(category) * bench.get(0).rate());
            return new Priced(Math.round(mid * 0.75), mid, Math.round(mid * 1.25), "LOW", "STATISTICAL", true);
        }
        throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "No price data for " + proc.code(), "procedureCode");
    }

    /**
     * The model's 10% quantile collapses for some inpatient procedures (e.g. knee replacement low ₹17k
     * against a mid of ₹1.15 lakh). Such rows are not shown; the estimate uses price statistics instead.
     */
    static boolean plausible(CostModelService.Quantiles q) {
        return q.low() >= Math.round(q.mid() * 0.4);
    }

    /** Narrow ranges get HIGH. Few trust/premium hospitals caps it at MEDIUM; tier 1 (no data) is always LOW. */
    static String modelConfidence(long low, long mid, long high, int tier, String category) {
        double width = mid == 0 ? 9 : (double) (high - low) / mid;
        int level = width < 0.5 ? 2 : width < 1.0 ? 1 : 0;
        if ("TRUST".equals(category) || "PRIVATE_PREMIUM".equals(category)) level = Math.min(level, 1);
        if (tier == 1) level = 0;
        return level >= 2 ? "HIGH" : level == 1 ? "MEDIUM" : "LOW";
    }

    static String roomFor(boolean admitted, String requested) {
        if (!admitted) return "NA";
        if (requested == null || requested.equals("NA")) return "GENERAL";
        return requested;
    }

    /** Approximate room charge per day; used only to adjust for a longer or shorter stay and to split items. */
    static long roomDayRate(String category, String room) {
        long general = switch (category) {
            case "GOVT" -> 300;
            case "TRUST" -> 1_000;
            case "PRIVATE_PREMIUM" -> 4_500;
            default -> 2_000;
        };
        return switch (room) {
            case "SEMI_PRIVATE" -> Math.round(general * 1.6);
            case "PRIVATE" -> Math.round(general * 2.5);
            case "NA" -> 0;
            default -> general;
        };
    }

    static double categoryMultiplier(String category) {
        return switch (category) {
            case "GOVT" -> 1.0;
            case "TRUST" -> 1.6;
            case "PRIVATE_PREMIUM" -> 4.0;
            default -> 2.5;
        };
    }

    /** Breaks the total into the lines families see on a bill. The lines add up to the total range. */
    static List<Item> items(ProcedureRow proc, Priced p, int stayDays, boolean admitted, long dayRate, boolean hindi) {
        List<Item> items = new ArrayList<>();
        if (!"PROCEDURE".equals(proc.type())) {
            items.add(new Item(hindi ? proc.nameHi() : proc.nameEn(), p.low(), p.high()));
            return items;
        }
        long roomLow = admitted ? Math.min(Math.round(stayDays * dayRate * 0.8), p.low() / 3) : 0;
        long roomHigh = admitted ? Math.min(Math.round(stayDays * dayRate * 1.2), p.high() / 3) : 0;
        long restLow = p.low() - roomLow, restHigh = p.high() - roomHigh;
        String[][] parts = {
                {"Surgery, implant and consumables", "ऑपरेशन, इम्प्लांट और सामग्री", "0.65"},
                {"Tests", "जाँचें", "0.10"},
                {"Medicines", "दवाइयाँ", "0.15"},
                {"Follow-up visits", "फ़ॉलो-अप", "0.10"}};
        long usedLow = 0, usedHigh = 0;
        for (int i = 0; i < parts.length; i++) {
            double share = Double.parseDouble(parts[i][2]);
            boolean last = i == parts.length - 1;
            long lo = last ? restLow - usedLow : Math.round(restLow * share);
            long hi = last ? restHigh - usedHigh : Math.round(restHigh * share);
            usedLow += lo;
            usedHigh += hi;
            items.add(new Item(hindi ? parts[i][1] : parts[i][0], lo, hi));
            if (i == 0 && admitted) {
                items.add(new Item(hindi ? "कमरा, " + stayDays + " दिन" : "Room, " + stayDays + " days", roomLow, roomHigh));
            }
        }
        return items;
    }

    private List<Source> sources(long procedureId, String method, boolean facilityPrice) {
        List<Source> out = new ArrayList<>();
        for (BenchmarkRow b : repo.benchmarks(procedureId)) {
            out.add(new Source(b.sourceName(), b.sourceYear(), b.sourceUrl()));
        }
        out.add(new Source(facilityPrice ? "Hospital's listed price range (synthetic)" : "Synthetic hospital prices", 2026, null));
        if ("ML".equals(method)) out.add(new Source("Parakh cost model (gradient boosting, synthetic data)", 2026, null));
        return out;
    }

    // ---------------- true cost ----------------

    public TrueCostResponse trueCost(long estimateId, TrueCostRequest req, AuthenticatedUser user, boolean hindi) {
        EstimateRow e = repo.find(estimateId).orElseThrow(this::notFound);
        // Someone else's saved estimate looks the same as a missing one.
        if (e.userId() != null && (user == null || !Objects.equals(e.userId(), user.id()))) throw notFound();

        Places.Place dest = destination(e);
        int distance;
        boolean sameTown = false;
        if (req.distanceKm() != null) {
            distance = req.distanceKm();
        } else {
            var home = Places.find(req.homeCity()).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR", "We don't know this town yet; please enter the distance in km", "distanceKm"));
            sameTown = home.name().equals(dest.name());
            distance = sameTown ? 10 : Places.roadKm(home.lat(), home.lng(), dest.lat(), dest.lng());
        }
        if (distance <= 15) sameTown = true;

        int trips = req.trips() == null ? 1 : req.trips();
        int attendants = req.attendants() == null ? 1 : req.attendants();
        int stayDays = req.stayDays() == null ? e.stayDays() : req.stayDays();
        var result = TrueCostCalculator.compute(new TrueCostCalculator.Inputs(distance, req.travelMode(), trips,
                attendants, stayDays, req.dailyWage(), sameTown), hindi);
        long trueTotal = e.mid() + result.extraTotal();

        Pmjay pmjay = pmjay(Boolean.TRUE.equals(req.hasPmjayCard()), e, result.extraTotal(), hindi);

        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put("city", dest.name());
        inputs.put("homeCity", req.homeCity());
        inputs.put("distanceKm", distance);
        inputs.put("travelMode", req.travelMode().name());
        inputs.put("trips", trips);
        inputs.put("attendants", attendants);
        inputs.put("stayDays", stayDays);
        inputs.put("dailyWage", req.dailyWage());
        inputs.put("hasPmjayCard", req.hasPmjayCard());
        repo.saveTrueCost(e.id(), trueTotal, toJson(inputs));

        return new TrueCostResponse(e.id(), e.mid(), distance, result.lines(), trueTotal, pmjay);
    }

    /**
     * PM-JAY is cashless for covered packages at empanelled hospitals, up to ₹5 lakh per family per year.
     * We can't verify empanelment, so the user confirms it (the toggle on the true-cost screen); the
     * out-of-pocket range keeps the costs around treatment plus up to 10% for items outside the package.
     */
    static Pmjay pmjay(boolean hasCard, EstimateRow e, long extras, boolean hindi) {
        String note = hindi ? "केवल PM-JAY से जुड़े अस्पतालों में; अस्पताल के आयुष्मान मित्र से पुष्टि करें।"
                : "Only at PM-JAY empanelled hospitals; check with the Ayushman Mitra at the hospital.";
        if (!hasCard) return new Pmjay(false, null, null, null, note);
        long covered = Math.min(e.mid(), TrueCostCalculator.PMJAY_COVER);
        long uncoveredTreatment = Math.max(0, e.mid() - TrueCostCalculator.PMJAY_COVER);
        long low = extras + uncoveredTreatment;
        long high = extras + uncoveredTreatment + Math.round(Math.min(e.high(), TrueCostCalculator.PMJAY_COVER) * 0.10);
        return new Pmjay(true, covered, low, high, note);
    }

    private Places.Place destination(EstimateRow e) {
        if (e.facilityId() != null) {
            var f = repo.facility(e.facilityId());
            if (f.isPresent()) return new Places.Place(f.get().city(), f.get().lat(), f.get().lng(), e.cityTier());
        }
        String city = null;
        try {
            if (e.inputsJson() != null) city = (String) json.readValue(e.inputsJson(), Map.class).get("city");
        } catch (Exception ignored) {
            // fall through to Bhopal
        }
        return Places.find(city).orElse(Places.find("Bhopal").orElseThrow());
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Estimate not found");
    }

    private String toJson(Object o) {
        try {
            return json.writeValueAsString(o);
        } catch (Exception e) {
            return "{}";
        }
    }
}
