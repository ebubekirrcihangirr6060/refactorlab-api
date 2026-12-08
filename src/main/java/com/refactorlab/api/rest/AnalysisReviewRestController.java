package com.refactorlab.api.rest;

import com.refactorlab.api.dto.AnalysisResultMapper;
import com.refactorlab.api.dto.AnalysisResultResponse;
import com.refactorlab.api.dto.AnalysisReviewRequest;
import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.ReviewStatus;
import com.refactorlab.api.service.AnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/analyses")
@Tag(name = "Analysis Reviews", description = "Modernizasyon analiz sonuçlarını listeleme ve inceleme onay/ret işlemleri (PATCH yalnızca REVIEWER)")
public class AnalysisReviewRestController {

    private final AnalysisService analysisService;

    public AnalysisReviewRestController(AnalysisService theAnalysisService) {
        analysisService = theAnalysisService;
    }

    @Operation(summary = "Analiz sonuçlarını listele (opsiyonel ?status=PENDING|APPROVED|REJECTED filtresi)")
    @GetMapping
    public List<AnalysisResultResponse> findAll(@RequestParam(required = false) String status) {
        List<AnalysisResult> theResults;
        if (status != null && !status.isBlank()) {
            ReviewStatus theStatus;
            try {
                theStatus = ReviewStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exc) {
                throw new InvalidRequestException("Geçersiz inceleme durumu: " + status + ". Geçerli değerler: PENDING, APPROVED, REJECTED");
            }
            theResults = analysisService.findByStatus(theStatus);
        } else {
            theResults = analysisService.findAll();
        }
        return theResults.stream()
                .map(AnalysisResultMapper::toResponse)
                .toList();
    }

    @Operation(summary = "Analiz sonucunu onayla veya reddet (APPROVED / REJECTED)")
    @PatchMapping("/{id}/review")
    public AnalysisResultResponse reviewAnalysis(@PathVariable int id,
                                                 @Valid @RequestBody AnalysisReviewRequest theRequest) {
        Authentication theAuth = SecurityContextHolder.getContext().getAuthentication();
        String theReviewerUsername = theAuth != null ? theAuth.getName() : null;
        return AnalysisResultMapper.toResponse(analysisService.review(id, theRequest, theReviewerUsername));
    }
}
