package com.neuralknights.parakh.assistant;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

/**
 * Every LLM call goes through here, so the keyword fallback lives in one place.
 * Groq is reached through Spring AI's OpenAI ChatModel (base-url in application.yml).
 *
 * Messages are sent as plain SystemMessage/UserMessage (no prompt templates, so JSON examples with
 * braces are safe), and typed answers are parsed here: the first {...} block in the reply is read
 * with Jackson, ignoring unknown fields and code fences. Any failure is logged and returns null.
 */
@Service
public class LlmService {

    private static final Logger log = LoggerFactory.getLogger(LlmService.class);

    private final ChatModel chat;
    private final ObjectMapper json;

    public LlmService(ChatModel chat, ObjectMapper json) {
        this.chat = chat;
        this.json = json.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    /** Plain text answer, or null if the LLM is unavailable. */
    public String ask(String system, String user) {
        try {
            return call(system, user);
        } catch (Exception e) {
            log.warn("LLM call failed, using fallback: {}", rootMessage(e));
            return null;
        }
    }

    /** Typed answer from a JSON reply, or null if the call fails or the reply can't be read. */
    public <T> T ask(String system, String user, Class<T> type) {
        String raw;
        try {
            raw = call(system + "\nRespond with a single JSON object only, no other text.", user);
        } catch (Exception e) {
            log.warn("LLM call failed ({}), using fallback: {}", type.getSimpleName(), rootMessage(e));
            return null;
        }
        try {
            return json.readValue(extractJson(raw), type);
        } catch (Exception e) {
            log.warn("LLM reply not readable as {} ({}); reply started: {}", type.getSimpleName(), rootMessage(e),
                    raw == null ? "null" : raw.substring(0, Math.min(150, raw.length())).replace('\n', ' '));
            return null;
        }
    }

    private String call(String system, String user) {
        var response = chat.call(new Prompt(List.of(new SystemMessage(system), new UserMessage(user))));
        return response.getResult().getOutput().getText();
    }

    /** The first '{' to the last '}', which drops ```json fences and any text around the object. */
    static String extractJson(String raw) {
        if (raw == null) throw new IllegalArgumentException("empty reply");
        int start = raw.indexOf('{'), end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) throw new IllegalArgumentException("no JSON object in reply");
        return raw.substring(start, end + 1);
    }

    private static String rootMessage(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        String m = String.valueOf(e.getMessage());
        return m.length() > 300 ? m.substring(0, 300) : m;
    }
}
