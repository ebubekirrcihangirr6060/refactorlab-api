package com.refactorlab.api.dto;

import java.time.LocalDateTime;

public record AnalysisResultResponse(
        int id,
        int snippetId,
        String engineName,
        String detectedSmells,
        String suggestedTechniques,
        String modernizationHint,
        String modernizedExample,
        String complexityBefore,
        String complexityAfter,
        LocalDateTime createdAt
) {
}
