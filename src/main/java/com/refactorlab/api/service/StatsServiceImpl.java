package com.refactorlab.api.service;

import com.refactorlab.api.dao.AnalysisResultDAO;
import com.refactorlab.api.dao.CodeSnippetDAO;
import com.refactorlab.api.dto.StatsResponse;
import com.refactorlab.api.entity.ReviewStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class StatsServiceImpl implements StatsService {

    private static final int TOP_SMELLS_LIMIT = 5;
    private static final String NO_OBVIOUS_SMELL = "No obvious smell";

    private final CodeSnippetDAO codeSnippetDAO;
    private final AnalysisResultDAO analysisResultDAO;

    public StatsServiceImpl(CodeSnippetDAO theCodeSnippetDAO, AnalysisResultDAO theAnalysisResultDAO) {
        codeSnippetDAO = theCodeSnippetDAO;
        analysisResultDAO = theAnalysisResultDAO;
    }

    @Override
    @Transactional(readOnly = true)
    public StatsResponse getStats() {
        Map<String, Long> snippetsByLanguage = safeMap(codeSnippetDAO.countByLanguage());
        Map<String, Long> snippetsByComplexity = safeMap(codeSnippetDAO.countByComplexityLevel());
        long totalSnippets = snippetsByLanguage.values().stream().mapToLong(Long::longValue).sum();

        Map<ReviewStatus, Long> rawStatusCounts = analysisResultDAO.countByReviewStatus();
        Map<String, Long> analysesByReviewStatus = new LinkedHashMap<>();
        for (ReviewStatus status : ReviewStatus.values()) {
            long count = rawStatusCounts != null ? rawStatusCounts.getOrDefault(status, 0L) : 0L;
            analysesByReviewStatus.put(status.name(), count);
        }
        long totalAnalyses = analysesByReviewStatus.values().stream().mapToLong(Long::longValue).sum();

        List<StatsResponse.SmellCount> topSmells = computeTopSmells(analysisResultDAO.findAllDetectedSmells());

        return new StatsResponse(
                totalSnippets,
                totalAnalyses,
                snippetsByLanguage,
                snippetsByComplexity,
                analysesByReviewStatus,
                topSmells
        );
    }

    private List<StatsResponse.SmellCount> computeTopSmells(List<String> detectedSmellsList) {
        if (detectedSmellsList == null || detectedSmellsList.isEmpty()) {
            return List.of();
        }
        Map<String, Long> counts = new HashMap<>();
        for (String rawSmells : detectedSmellsList) {
            if (rawSmells == null || rawSmells.isBlank()) {
                continue;
            }
            for (String token : rawSmells.split(",")) {
                String trimmed = token.trim();
                if (trimmed.isEmpty() || NO_OBVIOUS_SMELL.equalsIgnoreCase(trimmed)) {
                    continue;
                }
                counts.merge(trimmed, 1L, Long::sum);
            }
        }
        return counts.entrySet().stream()
                .sorted(Comparator.comparingLong(Map.Entry<String, Long>::getValue).reversed()
                        .thenComparing(Map.Entry::getKey))
                .limit(TOP_SMELLS_LIMIT)
                .map(entry -> new StatsResponse.SmellCount(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static Map<String, Long> safeMap(Map<String, Long> source) {
        return source == null ? Map.of() : Map.copyOf(source);
    }
}
