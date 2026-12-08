package com.refactorlab.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CodeSnippetRequest(
        @NotBlank(message = "title is required")
        @Size(max = 150, message = "title must be at most 150 characters")
        String title,

        @NotBlank(message = "language is required")
        @Pattern(regexp = "JAVA|SQL|JPQL|KOTLIN|CSHARP|PYTHON", message = "language must be one of JAVA, SQL, JPQL, KOTLIN, CSHARP, PYTHON")
        String language,

        @NotBlank(message = "sourceCode is required")
        String sourceCode,

        @Pattern(regexp = "LOW|MEDIUM|HIGH", message = "complexityLevel must be LOW, MEDIUM or HIGH")
        String complexityLevel,

        @Size(max = 50, message = "bottleneckType must be at most 50 characters")
        String bottleneckType
) {
}
