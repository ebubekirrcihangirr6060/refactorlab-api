package com.refactorlab.api.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Uygulama sınırları ve yapay zeka ayarları için doğrulanmış yapılandırma özellikleri.
 */
@Validated
@ConfigurationProperties("refactorlab")
public record RefactorLabProperties(
        @NotNull @Valid @DefaultValue Analysis analysis,
        @NotNull @Valid @DefaultValue Ai ai) {

    public record Analysis(
            @Min(1) @Max(200_000) @DefaultValue("10000") int maxCodeLength) {
    }

    public record Ai(
            @Min(0) @Max(50) @DefaultValue("5") int maxContextRules,
            @Min(1) @Max(32_768) @DefaultValue("1500") int maxOutputTokens,
            @Min(1) @Max(300) @DefaultValue("20") long timeoutSeconds,
            @Min(0) @Max(10_080) @DefaultValue("60") long cacheTtlMinutes) {
    }
}
