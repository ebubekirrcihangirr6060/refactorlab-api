package com.refactorlab.api.ai;

import java.util.List;

/**
 * Yapay zeka destekli veya kural tabanlı kod modernizasyon yanıtı.
 */
public record AiModernizationResponse(
        int snippetId,
        boolean aiUsed,
        String model,
        List<String> retrievedContext,
        String detectedSmells,
        String modernizedCode,
        String explanation,
        String complexityBefore,
        String complexityAfter
) {
}
