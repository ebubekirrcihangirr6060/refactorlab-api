package com.refactorlab.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RefactoringRuleRequest(
        @NotBlank(message = "smellName zorunludur")
        @Size(max = 100, message = "smellName en fazla 100 karakter olabilir")
        String smellName,

        @NotBlank(message = "category zorunludur")
        @Size(max = 50, message = "category en fazla 50 karakter olabilir")
        String category,

        @NotBlank(message = "technique zorunludur")
        @Size(max = 100, message = "technique en fazla 100 karakter olabilir")
        String technique,

        @Size(max = 1000, message = "description en fazla 1000 karakter olabilir")
        String description,

        @Size(max = 10000, message = "modernizedExample en fazla 10000 karakter olabilir")
        String modernizedExample
) {
}
