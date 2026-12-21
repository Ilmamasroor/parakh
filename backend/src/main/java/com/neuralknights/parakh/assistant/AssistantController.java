package com.neuralknights.parakh.assistant;

import com.neuralknights.parakh.assistant.AssistantDtos.*;
import com.neuralknights.parakh.common.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Public; the chat is linked to the user when a token is sent. */
@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {

    private final AssistantService assistant;

    public AssistantController(AssistantService assistant) {
        this.assistant = assistant;
    }

    @PostMapping("/messages")
    public MessageResponse message(@Valid @RequestBody MessageRequest req,
                                   @AuthenticationPrincipal AuthenticatedUser user,
                                   HttpServletRequest http) {
        // Use the last X-Forwarded-For entry: it is added by Render's proxy; earlier entries can be faked.
        String fwd = http.getHeader("X-Forwarded-For");
        String[] hops = fwd == null ? new String[0] : fwd.split(",");
        String client = hops.length > 0 && !hops[hops.length - 1].isBlank() ? hops[hops.length - 1].trim() : http.getRemoteAddr();
        return assistant.handle(req, user, client);
    }
}
