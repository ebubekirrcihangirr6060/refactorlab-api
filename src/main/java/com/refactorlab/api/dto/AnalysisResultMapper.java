package com.refactorlab.api.dto;

import com.refactorlab.api.common.DiffUtil;
import com.refactorlab.api.entity.AnalysisResult;

public final class AnalysisResultMapper {

    private AnalysisResultMapper() {
    }

    public static AnalysisResultResponse toResponse(AnalysisResult entity) {
        if (entity == null) {
            return null;
        }
        int snippetId = entity.getSnippet() != null ? entity.getSnippet().getId() : 0;
        String sourceCodeSnapshot = entity.getSourceCodeSnapshot();
        String unifiedDiff = DiffUtil.unifiedDiff(sourceCodeSnapshot, entity.getModernizedExample());
        return new AnalysisResultResponse(
                entity.getId(),
                snippetId,
                entity.getEngineName(),
                entity.getDetectedSmells(),
                entity.getSuggestedTechniques(),
                entity.getModernizationHint(),
                entity.getModernizedExample(),
                entity.getComplexityBefore(),
                entity.getComplexityAfter(),
                entity.getCreatedAt(),
                entity.getReviewStatus(),
                entity.getReviewedBy(),
                entity.getReviewedAt(),
                entity.getReviewComment(),
                sourceCodeSnapshot,
                unifiedDiff
        );
    }
}
