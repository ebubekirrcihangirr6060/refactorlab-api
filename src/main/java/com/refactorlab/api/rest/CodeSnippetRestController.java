package com.refactorlab.api.rest;

import com.refactorlab.api.dto.AnalysisResultMapper;
import com.refactorlab.api.dto.AnalysisResultResponse;
import com.refactorlab.api.dto.CodeSnippetMapper;
import com.refactorlab.api.dto.CodeSnippetRequest;
import com.refactorlab.api.dto.CodeSnippetResponse;
import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.service.AnalysisService;
import com.refactorlab.api.service.CodeSnippetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.Map;

// HTTP istek/cevaplarını yönetir; veritabanına doğrudan erişmez, Service'i çağırır
@RestController
@RequestMapping("/api/snippets")
@Tag(name = "Code Snippets", description = "Analiz edilecek legacy kod / SQL parçaları")
public class CodeSnippetRestController {

    private final CodeSnippetService codeSnippetService;
    private final AnalysisService analysisService;

    public CodeSnippetRestController(CodeSnippetService theCodeSnippetService, AnalysisService theAnalysisService) {
        codeSnippetService = theCodeSnippetService;
        analysisService = theAnalysisService;
    }

    @Operation(summary = "Tüm kod parçalarını sayfalı listele (opsiyonel language, complexity, bottleneck filtreleri ve sıralama)")
    @GetMapping
    public PageResponse<CodeSnippetResponse> findAll(
            @Parameter(description = "Sayfa numarası (0 tabanlı, >= 0)", example = "0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Sayfa boyutu (1-100 arası)", example = "10")
            @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "Sıralama alanı: id, title, language, createdAt", example = "id")
            @RequestParam(defaultValue = "id") String sort,
            @Parameter(description = "Sıralama yönü: asc veya desc", example = "asc")
            @RequestParam(defaultValue = "asc") String direction,
            @Parameter(description = "Opsiyonel dil filtresi (örn. JAVA, SQL)", example = "SQL")
            @RequestParam(required = false) String language,
            @Parameter(description = "Opsiyonel karmaşıklık seviyesi filtresi (LOW, MEDIUM, HIGH)", example = "HIGH")
            @RequestParam(required = false) String complexity,
            @Parameter(description = "Opsiyonel darboğaz/kod kokusu metin filtresi (en fazla 50 karakter)", example = "N+1")
            @RequestParam(required = false) String bottleneck) {
        return codeSnippetService.findPage(page, size, sort, direction, language, complexity, bottleneck);
    }

    @Operation(summary = "Kimliğe göre tek kod parçası getir")
    @GetMapping("/{snippetId}")
    public CodeSnippetResponse getSnippet(
            @Parameter(description = "Kod parçası kimliği", example = "1")
            @PathVariable int snippetId) {
        return CodeSnippetMapper.toResponse(codeSnippetService.findById(snippetId));
    }

    @Operation(summary = "Yeni kod parçası ekle (gövdedeki id yok sayılır)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<CodeSnippetResponse> addSnippet(@Valid @RequestBody CodeSnippetRequest theRequest,
                                                          Principal thePrincipal) {
        CodeSnippetResponse theCreated = CodeSnippetMapper.toResponse(
                codeSnippetService.save(CodeSnippetMapper.toEntity(theRequest), thePrincipal.getName()));
        return ResponseEntity.created(URI.create("/api/snippets/" + theCreated.id())).body(theCreated);
    }

    @Operation(summary = "Kod parçasını tamamen güncelle")
    @PutMapping("/{snippetId}")
    public CodeSnippetResponse updateSnippet(
            @Parameter(description = "Kod parçası kimliği", example = "1")
            @PathVariable int snippetId,
            @Valid @RequestBody CodeSnippetRequest theRequest) {
        return CodeSnippetMapper.toResponse(
                codeSnippetService.update(snippetId, CodeSnippetMapper.toEntity(theRequest)));
    }

    @Operation(summary = "Kod parçasını kısmen güncelle (sadece gönderilen alanlar, id değiştirilemez)")
    @PatchMapping("/{snippetId}")
    public CodeSnippetResponse patchSnippet(
            @Parameter(description = "Kod parçası kimliği", example = "1")
            @PathVariable int snippetId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Sadece değişecek alanlar. id, ownerUsername, createdAt gönderilemez.",
                    content = @Content(schema = @Schema(implementation = CodeSnippetRequest.class),
                            examples = @ExampleObject(value = "{\"title\": \"Yeni başlık\", \"complexityLevel\": \"LOW\"}")))
            @RequestBody Map<String, Object> thePatchPayload) {
        return CodeSnippetMapper.toResponse(codeSnippetService.patch(snippetId, thePatchPayload));
    }

    @Operation(summary = "Kod parçasını (ve analiz geçmişini) sil")
    @DeleteMapping("/{snippetId}")
    public Map<String, String> deleteSnippet(@PathVariable int snippetId) {
        codeSnippetService.deleteById(snippetId);
        return Map.of("message", "Deleted code snippet id - " + snippetId);
    }

    @Operation(summary = "Kod parçasını analiz et: kod kokuları, refactoring tekniği, Big-O tahmini")
    @PostMapping("/{snippetId}/analyses")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<AnalysisResultResponse> analyzeSnippet(@PathVariable int snippetId) {
        AnalysisResultResponse theCreated = AnalysisResultMapper.toResponse(analysisService.analyzeSnippet(snippetId));
        return ResponseEntity.created(URI.create("/api/analyses/" + theCreated.id())).body(theCreated);
    }

    @Operation(summary = "Kod parçasının analiz (revizyon) geçmişi")
    @GetMapping("/{snippetId}/analyses")
    public List<AnalysisResultResponse> getAnalyses(@PathVariable int snippetId) {
        return analysisService.findBySnippetId(snippetId)
                .stream()
                .map(AnalysisResultMapper::toResponse)
                .toList();
    }
}
