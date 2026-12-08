package com.refactorlab.api.dto;

import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.CodeSnippet;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class AnalysisResultMapperTest {

    @Test
    void toResponseCopiesAllFieldsAndFlattensSnippetToId() {
        CodeSnippet snippet = new CodeSnippet("T", "JAVA", "x", "HIGH", null);
        snippet.setId(42);
        AnalysisResult e = new AnalysisResult();
        e.setId(3);
        e.setSnippet(snippet);
        e.setEngineName("JavaCodeSmellEngine");
        e.setDetectedSmells("N+1");
        e.setSuggestedTechniques("Batch");
        e.setModernizationHint("hint");
        e.setModernizedExample("example");
        e.setComplexityBefore("O(n^2)");
        e.setComplexityAfter("O(n)");
        LocalDateTime now = LocalDateTime.now();
        e.setCreatedAt(now);

        AnalysisResultResponse r = AnalysisResultMapper.toResponse(e);

        assertThat(r).isEqualTo(new AnalysisResultResponse(3, 42, "JavaCodeSmellEngine", "N+1", "Batch",
                "hint", "example", "O(n^2)", "O(n)", now,
                e.getReviewStatus(), null, null, null));
    }

    @Test
    void nullEntityMapsToNullAndMissingSnippetToZero() {
        assertThat(AnalysisResultMapper.toResponse(null)).isNull();
        assertThat(AnalysisResultMapper.toResponse(new AnalysisResult()).snippetId()).isZero();
    }
}
