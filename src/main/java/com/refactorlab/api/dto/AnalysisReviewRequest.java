package com.refactorlab.api.dto;

import com.refactorlab.api.entity.ReviewStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AnalysisReviewRequest(
        @NotNull(message = "İnceleme durumu zorunludur")
        ReviewStatus status,
        @Size(max = 500, message = "İnceleme yorumu en fazla 500 karakter olabilir")
        String comment
) {
}
