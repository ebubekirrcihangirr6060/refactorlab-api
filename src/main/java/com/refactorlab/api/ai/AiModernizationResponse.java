package com.refactorlab.api.ai;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Yapay zeka destekli veya kural tabanlı kod modernizasyon yanıtı.
 */
public record AiModernizationResponse(
        int snippetId,
        boolean aiUsed,
        String model,
        List<String> retrievedContext,
        String detectedSmells,
        String modernizedCode,
        String explanation,
        String complexityBefore,
        String complexityAfter,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        Integer analysisId,
        String unifiedDiff
) {
    public AiModernizationResponse(
            int snippetId,
            boolean aiUsed,
            String model,
            List<String> retrievedContext,
            String detectedSmells,
            String modernizedCode,
            String explanation,
            String complexityBefore,
            String complexityAfter
    ) {
        this(snippetId, aiUsed, model, retrievedContext, detectedSmells,
                modernizedCode, explanation, complexityBefore, complexityAfter, null, "");
    }

    public AiModernizationResponse(
            int snippetId,
            boolean aiUsed,
            String model,
            List<String> retrievedContext,
            String detectedSmells,
            String modernizedCode,
            String explanation,
            String complexityBefore,
            String complexityAfter,
            Integer analysisId
    ) {
        this(snippetId, aiUsed, model, retrievedContext, detectedSmells,
                modernizedCode, explanation, complexityBefore, complexityAfter, analysisId, "");
    }
}
