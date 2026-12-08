package com.refactorlab.api.dto;

public record RefactoringRuleResponse(
        int id,
        String smellName,
        String category,
        String technique,
        String description,
        String modernizedExample
) {
}
