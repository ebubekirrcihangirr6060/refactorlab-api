package com.refactorlab.api.rest;

import com.refactorlab.api.ai.AiModernizationResponse;
import com.refactorlab.api.ai.AiModernizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/snippets")
@Tag(name = "AI Modernization", description = "Spring AI ve RAG tabanlı kod modernizasyon önerileri")
public class AiModernizationRestController {

    private final AiModernizationService aiModernizationService;

    public AiModernizationRestController(AiModernizationService theAiModernizationService) {
        this.aiModernizationService = theAiModernizationService;
    }

    @Operation(summary = "Kod parçası için yapay zeka (RAG) destekli modernizasyon önerisi üret (opsiyonel ?persist=true ile inceleme kuyruğuna kaydet)")
    @PostMapping("/{id}/ai-modernization")
    public AiModernizationResponse modernize(
            @PathVariable int id,
            @Parameter(description = "true ise sonucu AnalysisResult (PENDING) olarak inceleme kuyruğuna kaydeder", example = "false")
            @RequestParam(defaultValue = "false") boolean persist) {
        return aiModernizationService.modernize(id, persist);
    }
}
