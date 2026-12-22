package com.refactorlab.api.rest;

import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.dto.RefactoringRuleMapper;
import com.refactorlab.api.dto.RefactoringRuleRequest;
import com.refactorlab.api.dto.RefactoringRuleResponse;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.service.RefactoringRuleService;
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
import java.util.Map;

@RestController
@RequestMapping("/api/rules")
@Tag(name = "Refactoring Rules", description = "Kurumsal refactoring kuralları (yazma işlemleri yalnızca REVIEWER)")
public class RefactoringRuleRestController {

    private final RefactoringRuleService refactoringRuleService;

    public RefactoringRuleRestController(RefactoringRuleService theRefactoringRuleService) {
        refactoringRuleService = theRefactoringRuleService;
    }

    @Operation(summary = "Tüm kuralları sayfalı listele (opsiyonel ?category=Bloaters filtresi)")
    @GetMapping
    public PageResponse<RefactoringRuleResponse> findAll(
            @Parameter(description = "Sayfa numarası (0 tabanlı, >= 0)", example = "0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Sayfa boyutu (1-100 arası)", example = "10")
            @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "Opsiyonel kategori filtresi (örn. Bloaters)", example = "Bloaters")
            @RequestParam(required = false) String category) {
        PageResponse<RefactoringRule> thePage = refactoringRuleService.findPage(page, size, category);
        return new PageResponse<>(thePage.content().stream().map(RefactoringRuleMapper::toResponse).toList(),
                thePage.page(), thePage.size(), thePage.totalElements(), thePage.totalPages());
    }

    @Operation(summary = "Kimliğe göre tek kural getir")
    @GetMapping("/{ruleId}")
    public RefactoringRuleResponse getRule(@PathVariable int ruleId) {
        return RefactoringRuleMapper.toResponse(refactoringRuleService.findById(ruleId));
    }

    @Operation(summary = "Yeni kural ekle")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<RefactoringRuleResponse> addRule(@Valid @RequestBody RefactoringRuleRequest theRequest) {
        // DTO'da id yoktur: istemcinin gönderdiği id yok sayılır
        RefactoringRule theRule = refactoringRuleService.save(RefactoringRuleMapper.toEntity(theRequest));
        return ResponseEntity.created(URI.create("/api/rules/" + theRule.getId()))
                .body(RefactoringRuleMapper.toResponse(theRule));
    }

    @Operation(summary = "Kuralı tamamen güncelle")
    @PutMapping("/{ruleId}")
    public RefactoringRuleResponse updateRule(@PathVariable int ruleId,
                                              @Valid @RequestBody RefactoringRuleRequest theRequest) {
        return RefactoringRuleMapper.toResponse(
                refactoringRuleService.update(ruleId, RefactoringRuleMapper.toEntity(theRequest)));
    }

    @Operation(summary = "Kuralı kısmen güncelle")
    @PatchMapping("/{ruleId}")
    public RefactoringRuleResponse patchRule(@PathVariable int ruleId,
                                     @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Sadece değişecek alanlar. id gönderilemez.",
                                             content = @Content(schema = @Schema(implementation = RefactoringRuleRequest.class),
                                                     examples = @ExampleObject(value = "{\"technique\": \"Extract Method\"}")))
                                     @RequestBody Map<String, Object> thePatchPayload) {
        return RefactoringRuleMapper.toResponse(refactoringRuleService.patch(ruleId, thePatchPayload));
    }

    @Operation(summary = "Kuralı sil")
    @DeleteMapping("/{ruleId}")
    public Map<String, String> deleteRule(@PathVariable int ruleId) {
        refactoringRuleService.deleteById(ruleId);
        return Map.of("message", "Deleted refactoring rule id - " + ruleId);
    }
}
