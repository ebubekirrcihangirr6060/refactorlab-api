package com.refactorlab.api.ai;

/**
 * LLM yapılandırılmış çıktı (structured output) hedef kaydı.
 */
public record LlmModernization(
        String modernizedCode,
        String explanation,
        String complexityAfter
) {
}
