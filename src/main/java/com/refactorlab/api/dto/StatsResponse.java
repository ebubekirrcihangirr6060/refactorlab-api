package com.refactorlab.api.dto;

import java.util.List;
import java.util.Map;

public record StatsResponse(
        long totalSnippets,
        long totalAnalyses,
        Map<String, Long> snippetsByLanguage,
        Map<String, Long> snippetsByComplexityLevel,
        Map<String, Long> analysesByReviewStatus,
        List<SmellCount> topDetectedSmells
) {
    public record SmellCount(String smell, long count) {
    }
}
