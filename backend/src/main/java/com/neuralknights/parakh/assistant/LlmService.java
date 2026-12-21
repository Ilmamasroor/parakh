package com.neuralknights.parakh.assistant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Every LLM call goes through here, so the keyword fallback lives in one place.
 * Groq is reached through Spring AI's OpenAI client (base-url in application.yml).
 * Failures are logged (without the prompt) and return null so callers fall back.
 */
@Service
public class LlmService {

    private static final Logger log = LoggerFactory.getLogger(LlmService.class);

    private final ChatClient chat;

    public LlmService(ChatClient.Builder builder) {
        this.chat = builder.build();
    }

    public String ask(String system, String user) {
        try {
            return chat.prompt().system(system).user(user).call().content();
        } catch (Exception e) {
            log.warn("LLM call failed, using fallback: {}", rootMessage(e));
            return null;
        }
    }

    public <T> T ask(String system, String user, Class<T> type) {
        try {
            return chat.prompt().system(system).user(user).call().entity(type);
        } catch (Exception e) {
            log.warn("LLM call failed ({}), using fallback: {}", type.getSimpleName(), rootMessage(e));
            return null;
        }
    }

    private static String rootMessage(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        String m = String.valueOf(e.getMessage());
        return m.length() > 300 ? m.substring(0, 300) : m;
    }
}