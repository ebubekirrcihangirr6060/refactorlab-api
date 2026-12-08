package com.refactorlab.api.rest;

import com.refactorlab.api.dto.AnalysisResultMapper;
import com.refactorlab.api.dto.AnalysisResultResponse;
import com.refactorlab.api.dto.AnalysisReviewRequest;
import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.service.AnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analyses")
@Tag(name = "Analysis Reviews", description = "Modernizasyon analiz sonuçlarını listeleme ve inceleme onay/ret işlemleri (PATCH yalnızca REVIEWER)")
public class AnalysisReviewRestController {

    private final AnalysisService analysisService;

    public AnalysisReviewRestController(AnalysisService theAnalysisService) {
        analysisService = theAnalysisService;
    }

    @Operation(summary = "Analiz sonuçlarını sayfalı listele (opsiyonel ?status=PENDING|APPROVED|REJECTED filtresi)")
    @GetMapping
    public PageResponse<AnalysisResultResponse> findAll(
            @Parameter(description = "Sayfa numarası (0 tabanlı, >= 0)", example = "0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Sayfa boyutu (1-100 arası)", example = "10")
            @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "Opsiyonel inceleme durumu filtresi (PENDING, APPROVED, REJECTED)", example = "PENDING")
            @RequestParam(required = false) String status) {
        return analysisService.findPage(page, size, status);
    }

    @Operation(summary = "Kimliğe göre tek analiz sonucu getir")
    @GetMapping("/{id}")
    public AnalysisResultResponse findById(@PathVariable int id) {
        return analysisService.findById(id);
    }

    @Operation(summary = "Analiz sonucunu Markdown raporu olarak indir")
    @GetMapping("/{id}/export")
    public ResponseEntity<String> exportAnalysis(
            @PathVariable int id,
            @Parameter(description = "Dışa aktarma biçimi (desteklenen: markdown)", example = "markdown")
            @RequestParam(defaultValue = "markdown") String format) {
        String markdown = analysisService.exportMarkdown(id, format);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/markdown;charset=UTF-8"));
        headers.setContentDisposition(ContentDisposition.attachment().filename("analysis-" + id + ".md").build());
        return ResponseEntity.ok().headers(headers).body(markdown);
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
