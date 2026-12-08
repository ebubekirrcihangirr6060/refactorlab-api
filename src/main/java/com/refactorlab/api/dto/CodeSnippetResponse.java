package com.refactorlab.api.dto;

import java.time.LocalDateTime;

public record CodeSnippetResponse(
        int id,
        String title,
        String language,
        String sourceCode,
        String complexityLevel,
        String bottleneckType,
        String ownerUsername,
        LocalDateTime createdAt
) {
}
