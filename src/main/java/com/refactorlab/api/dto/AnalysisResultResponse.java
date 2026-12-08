package com.refactorlab.api.dto;

import com.refactorlab.api.entity.ReviewStatus;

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
        LocalDateTime createdAt,
        ReviewStatus reviewStatus,
        String reviewedBy,
        LocalDateTime reviewedAt,
        String reviewComment,
        String sourceCodeSnapshot,
        String unifiedDiff
) {
    public AnalysisResultResponse(
            int id,
            int snippetId,
            String engineName,
            String detectedSmells,
            String suggestedTechniques,
            String modernizationHint,
            String modernizedExample,
            String complexityBefore,
            String complexityAfter,
            LocalDateTime createdAt,
            ReviewStatus reviewStatus,
            String reviewedBy,
            LocalDateTime reviewedAt,
            String reviewComment
    ) {
        this(id, snippetId, engineName, detectedSmells, suggestedTechniques, modernizationHint,
                modernizedExample, complexityBefore, complexityAfter, createdAt, reviewStatus,
                reviewedBy, reviewedAt, reviewComment, null, "");
    }
}
