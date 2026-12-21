package com.neuralknights.parakh.assistant;

import com.neuralknights.parakh.assistant.AssistantDtos.*;
import com.neuralknights.parakh.common.ApiException;
import com.neuralknights.parakh.common.AuthenticatedUser;
import com.neuralknights.parakh.common.GeoUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;

/**
 * Symptom to specialty, never a diagnosis. Order: strip personal details, keyword red-flag check,
 * then one LLM call (which can also flag an emergency), then a no-diagnosis post-check. If Groq
 * fails, a keyword map still answers with fallback=true.
 */
@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    static final int RATE_LIMIT_PER_MINUTE = 30;
    private static final double BHOPAL_LAT = 23.2599, BHOPAL_LNG = 77.4126;
    private static final Pattern DIAGNOSIS = Pattern.compile(
            "(?i)\\b(you have|you are suffering from|you're suffering from|your diagnosis|diagnosed with|it is definitely|this is definitely)\\b"
                    + "|आपको .{1,30}(बीमारी|रोग) है|आपको .{1,30} हो गया है");

    private static final String SYSTEM = """
            You are Parakh, a health navigation assistant for families in Madhya Pradesh, India.
            Your job: suggest which kind of doctor (specialty) to see, and give short general guidance.
            Rules you must always follow:
            - Never diagnose. Never name a disease the person "has". Never prescribe or name medicines or doses.
            - Suggest 1 or 2 specialties, using only these codes: %s.
            - If the message describes a possible emergency (chest pain, trouble breathing, stroke signs,
              heavy bleeding, unconsciousness, seizure, poisoning, serious injury, self-harm), set emergency=true.
            - Reply in %s, in simple words, at most 80 words.
            - End the reply with: "%s"
            Return JSON exactly like: {"emergency": false, "reply": "...", "specialtyCodes": ["ORTHO"]}""";

    private final JdbcTemplate db;
    private final LlmService llm;
    private final Map<String, Deque<Long>> calls = new ConcurrentHashMap<>();

    public AssistantService(JdbcTemplate db, LlmService llm) {
        this.db = db;
        this.llm = llm;
    }

    public MessageResponse handle(MessageRequest req, AuthenticatedUser user, String clientKey) {
        rateLimit(user != null ? "u" + user.id() : "ip" + clientKey);
        boolean hindi = "hi".equals(req.language()) || (req.language() == null && hasDevanagari(req.message()));
        String text = PiiScrubber.scrub(req.message().trim());
        long sessionId = session(req.sessionId(), user, hindi ? "hi" : "en");
        saveMessage(sessionId, "USER", text, false, null);

        // 1. Keyword red flags first: an emergency never waits for the LLM.
        RedFlagDetector.Kind kind = RedFlagDetector.detect(text);
        if (kind != RedFlagDetector.Kind.NONE) return emergency(sessionId, kind, req, hindi, false);

        // 2. One LLM call; it may also spot an emergency the keywords missed.
        Map<String, String[]> specialties = specialties();
        String disclaimer = hindi ? "कृपया किसी योग्य डॉक्टर से सलाह लें।" : "Please consult a qualified doctor.";
        LlmAnswer answer = llm.ask(String.format(SYSTEM, String.join(", ", specialties.keySet()),
                hindi ? "Hindi (Devanagari script)" : "English", disclaimer), text, LlmAnswer.class);
        if (answer != null && answer.emergency()) return emergency(sessionId, RedFlagDetector.Kind.EMERGENCY, req, hindi, false);

        boolean fallback = answer == null || answer.reply() == null || answer.reply().isBlank();
        if (answer != null && fallback) log.warn("LLM answer had no reply text; using keyword fallback");
        List<String> codes = new ArrayList<>();
        if (!fallback && answer.specialtyCodes() != null) {
            for (String c : answer.specialtyCodes()) {
                String code = c == null ? "" : c.trim().toUpperCase();
                if (specialties.containsKey(code) && !code.equals("EMERG") && !codes.contains(code)) codes.add(code);
                if (codes.size() == 2) break;
            }
        }
        if (codes.isEmpty()) codes = SpecialtyKeywords.match(text);

        List<SpecialtyRef> refs = new ArrayList<>();
        for (String c : codes) {
            String[] n = specialties.get(c);
            refs.add(new SpecialtyRef(c, n == null ? c : (hindi ? n[1] + " (" + n[0] + ")" : n[0])));
        }
        String names = String.join(hindi ? " या " : " or ", refs.stream().map(SpecialtyRef::name).toList());
        String reply;
        if (fallback || DIAGNOSIS.matcher(answer.reply()).find()) {
            reply = hindi ? "आपके बताए लक्षणों के लिए " + names + " से मिलना ठीक रहेगा। यह निदान नहीं है। " + disclaimer
                    : "For what you describe, it would help to see " + names + ". This is not a diagnosis. " + disclaimer;
        } else {
            reply = answer.reply().trim();
            if (!reply.contains(disclaimer)) reply = reply + " " + disclaimer;
        }
        saveMessage(sessionId, "ASSISTANT", reply, false, String.join(",", codes));
        return new MessageResponse(sessionId, false, fallback, reply, refs,
                List.of("FIND_FACILITIES", "ESTIMATE_COST"), null, null, null);
    }

    private MessageResponse emergency(long sessionId, RedFlagDetector.Kind kind, MessageRequest req, boolean hindi,
                                      boolean fallback) {
        String reply;
        String helpline = null;
        if (kind == RedFlagDetector.Kind.SELF_HARM) {
            helpline = "14416";
            reply = hindi ? "आप अकेले नहीं हैं। अभी 108 पर कॉल करें, या Tele-MANAS हेल्पलाइन 14416 पर बात करें (24 घंटे, मुफ़्त)। "
                    + "किसी भरोसेमंद व्यक्ति को अपने पास बुलाएँ।"
                    : "You are not alone. Please call 108 now, or talk to the Tele-MANAS helpline at 14416 (free, 24 hours). "
                    + "Ask someone you trust to be with you.";
        } else {
            reply = hindi ? "यह आपातकाल हो सकता है। अभी 108 पर कॉल करें, या सबसे पास के आपातकालीन अस्पताल जाएँ।"
                    : "This may be an emergency. Call 108 now, or go to the nearest emergency hospital.";
        }
        saveMessage(sessionId, "ASSISTANT", reply, true, "EMERG");
        return new MessageResponse(sessionId, true, fallback, reply, null, null, "108", helpline,
                nearestEmergency(req.lat(), req.lng()));
    }

    List<NearbyEmergency> nearestEmergency(Double lat, Double lng) {
        double la = lat != null && lng != null ? lat : BHOPAL_LAT;
        double ln = lat != null && lng != null ? lng : BHOPAL_LNG;
        List<NearbyEmergency> all = db.query("SELECT id, name, lat, lng FROM facilities WHERE has_emergency",
                (rs, n) -> new NearbyEmergency(rs.getLong(1), rs.getString(2),
                        GeoUtils.distanceKm(la, ln, rs.getDouble(3), rs.getDouble(4)), rs.getDouble(3), rs.getDouble(4), null));
        return all.stream().sorted(Comparator.comparingDouble(NearbyEmergency::distanceKm)).limit(3).toList();
    }

    private Map<String, String[]> specialties() {
        Map<String, String[]> m = new LinkedHashMap<>();
        db.query("SELECT code, name_en, name_hi FROM specialties ORDER BY id",
                rs -> { m.put(rs.getString(1), new String[] {rs.getString(2), rs.getString(3)}); });
        return m;
    }

    private long session(Long sessionId, AuthenticatedUser user, String language) {
        if (sessionId != null) {
            var owner = db.query("SELECT user_id FROM chat_sessions WHERE id = ?",
                    (rs, n) -> new Long[] {rs.getObject(1, Long.class)}, sessionId);
            if (!owner.isEmpty()) {
                Long o = owner.get(0)[0];
                boolean mine = o == null ? user == null : user != null && Objects.equals(o, user.id());
                if (mine) return sessionId;
            }
            // Unknown or someone else's session: start a new one rather than reveal it exists.
        }
        var keys = new GeneratedKeyHolder();
        db.update(con -> {
            var ps = con.prepareStatement("INSERT INTO chat_sessions (user_id, language) VALUES (?, ?)", new String[] {"id"});
            ps.setObject(1, user == null ? null : user.id());
            ps.setString(2, language);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    private void saveMessage(long sessionId, String sender, String content, boolean emergency, String codes) {
        db.update("INSERT INTO chat_messages (session_id, sender, content, emergency, specialty_codes) VALUES (?, ?, ?, ?, ?)",
                sessionId, sender, content, emergency, codes);
    }

    void rateLimit(String key) {
        long now = System.currentTimeMillis();
        Deque<Long> q = calls.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > 60_000) q.pollFirst();
            if (q.size() >= RATE_LIMIT_PER_MINUTE) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                        "Too many messages. Please wait a minute and try again.");
            }
            q.addLast(now);
        }
    }

    static boolean hasDevanagari(String s) {
        return s != null && s.codePoints().anyMatch(c -> c >= 0x0900 && c <= 0x097F);
    }
}
