package com.refactorlab.api.dto;

import com.refactorlab.api.entity.RefactoringRule;

public final class RefactoringRuleMapper {

    private RefactoringRuleMapper() {
    }

    public static RefactoringRule toEntity(RefactoringRuleRequest request) {
        if (request == null) {
            return null;
        }
        return new RefactoringRule(
                request.smellName(),
                request.category(),
                request.technique(),
                request.description(),
                request.modernizedExample()
        );
    }

    public static RefactoringRuleResponse toResponse(RefactoringRule entity) {
        if (entity == null) {
            return null;
        }
        return new RefactoringRuleResponse(
                entity.getId(),
                entity.getSmellName(),
                entity.getCategory(),
                entity.getTechnique(),
                entity.getDescription(),
                entity.getModernizedExample()
        );
    }
}
