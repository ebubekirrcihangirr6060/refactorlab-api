package com.refactorlab.api.ai;

/**
 * Kod parçaları için RAG + LLM destekli modernizasyon servisi.
 */
public interface AiModernizationService {

    AiModernizationResponse modernize(int snippetId);

    AiModernizationResponse modernize(int snippetId, boolean persist);
}
