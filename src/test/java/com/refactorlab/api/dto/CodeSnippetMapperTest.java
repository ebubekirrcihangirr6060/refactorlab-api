package com.refactorlab.api.dto;

import com.refactorlab.api.entity.CodeSnippet;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class CodeSnippetMapperTest {

    @Test
    void toEntityCopiesAllFieldsAndLeavesServerFieldsEmpty() {
        CodeSnippet e = CodeSnippetMapper.toEntity(new CodeSnippetRequest("T", "SQL", "SELECT 1", "LOW", "Select Star"));

        assertThat(e.getTitle()).isEqualTo("T");
        assertThat(e.getLanguage()).isEqualTo("SQL");
        assertThat(e.getSourceCode()).isEqualTo("SELECT 1");
        assertThat(e.getComplexityLevel()).isEqualTo("LOW");
        assertThat(e.getBottleneckType()).isEqualTo("Select Star");
        assertThat(e.getId()).isZero();
        assertThat(e.getOwnerUsername()).isNull();
        assertThat(e.getCreatedAt()).isNull();
    }

    @Test
    void toResponseCopiesAllFields() {
        CodeSnippet e = new CodeSnippet("T", "JAVA", "x", "HIGH", "N+1 Query");
        e.setId(7);
        e.setOwnerUsername("developer");
        LocalDateTime now = LocalDateTime.now();
        e.setCreatedAt(now);

        CodeSnippetResponse r = CodeSnippetMapper.toResponse(e);

        assertThat(r).isEqualTo(new CodeSnippetResponse(7, "T", "JAVA", "x", "HIGH", "N+1 Query", "developer", now));
    }

    @Test
    void nullsMapToNull() {
        assertThat(CodeSnippetMapper.toEntity(null)).isNull();
        assertThat(CodeSnippetMapper.toResponse(null)).isNull();
    }

    @Test
    void requestValidationRejectsBadInput() {
        var validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertThat(validator.validate(new CodeSnippetRequest("", "COBOL", " ", "EXTREME", null))).hasSize(4);
        assertThat(validator.validate(new CodeSnippetRequest("ok", "JAVA", "int x;", null, null))).isEmpty();
    }
}
