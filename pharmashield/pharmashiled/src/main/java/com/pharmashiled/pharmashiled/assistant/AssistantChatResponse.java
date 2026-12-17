package com.pharmashiled.pharmashiled.assistant;

import java.util.List;

public record AssistantChatResponse(
        String answer,
        AssistantIntent intent,
        List<AssistantCitation> citations,
        boolean aiGenerated,
        String disclaimer
) {
}
