package com.neuralknights.parakh.assistant;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Every LLM call goes through here, so the keyword fallback lives in one place.
 * Groq is reached through Spring AI's OpenAI client (base-url in application.yml).
 */
@Service
public class LlmService {

    private final ChatClient chat;

    public LlmService(ChatClient.Builder builder) {
        this.chat = builder.build();
    }

    /** Plain text answer. Returns null if the LLM is unavailable, so callers can fall back. */
    public String ask(String system, String user) {
        try {
            return chat.prompt().system(system).user(user).call().content();
        } catch (Exception e) {
            return null;
        }
    }

    /** Typed answer, e.g. ask(system, user, RedFlagCheck.class). Returns null on failure. */
    public <T> T ask(String system, String user, Class<T> type) {
        try {
            return chat.prompt().system(system).user(user).call().entity(type);
        } catch (Exception e) {
            return null;
        }
    }
}
