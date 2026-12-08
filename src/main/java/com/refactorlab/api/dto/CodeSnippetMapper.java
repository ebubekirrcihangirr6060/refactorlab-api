package com.refactorlab.api.dto;

import com.refactorlab.api.entity.CodeSnippet;

public final class CodeSnippetMapper {

    private CodeSnippetMapper() {
    }

    public static CodeSnippet toEntity(CodeSnippetRequest request) {
        if (request == null) {
            return null;
        }
        return new CodeSnippet(
                request.title(),
                request.language(),
                request.sourceCode(),
                request.complexityLevel(),
                request.bottleneckType()
        );
    }

    public static CodeSnippetResponse toResponse(CodeSnippet entity) {
        if (entity == null) {
            return null;
        }
        return new CodeSnippetResponse(
                entity.getId(),
                entity.getTitle(),
                entity.getLanguage(),
                entity.getSourceCode(),
                entity.getComplexityLevel(),
                entity.getBottleneckType(),
                entity.getOwnerUsername(),
                entity.getCreatedAt()
        );
    }
}
