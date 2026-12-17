package com.pharmashiled.pharmashiled.assistant;

public record AssistantCitation(
        String title,
        String publisher,
        String jurisdiction,
        String url,
        String excerpt,
        String updatedAt
) {
}
