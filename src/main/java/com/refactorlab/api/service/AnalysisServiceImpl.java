package com.refactorlab.api.service;

import com.refactorlab.api.common.AnalysisEngine;
import com.refactorlab.api.common.DiffUtil;
import com.refactorlab.api.common.RefactoringCatalog;
import com.refactorlab.api.dao.AnalysisResultDAO;
import com.refactorlab.api.dao.CodeSnippetDAO;
import com.refactorlab.api.dao.RefactoringRuleDAO;
import com.refactorlab.api.dto.AnalysisResultMapper;
import com.refactorlab.api.dto.AnalysisResultResponse;
import com.refactorlab.api.dto.AnalysisReviewRequest;
import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.CodeSnippet;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.entity.ReviewStatus;
import com.refactorlab.api.rest.AnalysisResultNotFoundException;
import com.refactorlab.api.rest.CodeSnippetNotFoundException;
import com.refactorlab.api.rest.InvalidRequestException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AnalysisServiceImpl implements AnalysisService {

    static final String METRIC_ANALYSIS_COUNT = "refactorlab.analysis.count";

    private final CodeSnippetDAO codeSnippetDAO;
    private final AnalysisResultDAO analysisResultDAO;
    private final RefactoringRuleDAO refactoringRuleDAO;
    private final List<AnalysisEngine> analysisEngines;
    private final RefactoringCatalog refactoringCatalog;
    private final MeterRegistry meterRegistry;

    AnalysisServiceImpl(CodeSnippetDAO theCodeSnippetDAO,
                        AnalysisResultDAO theAnalysisResultDAO,
                        RefactoringRuleDAO theRefactoringRuleDAO,
                        List<AnalysisEngine> theAnalysisEngines,
                        RefactoringCatalog theRefactoringCatalog) {
        this(theCodeSnippetDAO, theAnalysisResultDAO, theRefactoringRuleDAO,
                theAnalysisEngines, theRefactoringCatalog, new SimpleMeterRegistry());
    }

    @Autowired
    public AnalysisServiceImpl(CodeSnippetDAO theCodeSnippetDAO,
                               AnalysisResultDAO theAnalysisResultDAO,
                               RefactoringRuleDAO theRefactoringRuleDAO,
                               List<AnalysisEngine> theAnalysisEngines,
                               @Lazy RefactoringCatalog theRefactoringCatalog,                  // @Lazy -> ilk kullanımda oluşur
                               MeterRegistry theMeterRegistry) {
        codeSnippetDAO = theCodeSnippetDAO;
        analysisResultDAO = theAnalysisResultDAO;
        refactoringRuleDAO = theRefactoringRuleDAO;
        analysisEngines = theAnalysisEngines == null ? List.of() : List.copyOf(theAnalysisEngines);
        refactoringCatalog = theRefactoringCatalog;
        meterRegistry = theMeterRegistry == null ? new SimpleMeterRegistry() : theMeterRegistry;
    }

    // Analiz yapılır ve sonucu (revizyon) kaydedilir: tek transaction
    @Override
    @Transactional
    public AnalysisResult analyzeSnippet(int theSnippetId) {
        CodeSnippet theSnippet = findSnippet(theSnippetId);
        CodeSnippetServiceImpl.requireOwnerOrReviewer(
                theSnippet,
                "Bu kod parcasini yalnizca sahibi veya REVIEWER analiz edebilir."
        );

        // Dile göre motor seçimi
        String theLanguage = theSnippet.getLanguage();
        AnalysisEngine theEngine = analysisEngines.stream()
                .filter(engine -> engine.supports(theLanguage))
                .findFirst()
                .orElse(null);
        if (theEngine == null) {
            AnalysisResult theUnsupported = buildUnsupportedLanguageResult(theSnippet);
            analysisResultDAO.save(theUnsupported);
            recordAnalysisMetric(theUnsupported.getEngineName());
            return theUnsupported;
        }
        AnalysisResult theResult = theEngine.analyze(theSnippet.getSourceCode());

        // Kurallar tek sorguyla okunur (koku başına ayrı sorgu = N+1 olurdu)
        Map<String, RefactoringRule> theRulesBySmell = new HashMap<>();
        for (RefactoringRule theRule : refactoringRuleDAO.findAll()) {
            theRulesBySmell.put(theRule.getSmellName(), theRule);
        }

        // Her koku için: önce DB'deki kurumsal kural, yoksa Fowler kataloğu
        List<String> theTechniques = new ArrayList<>();
        List<String> theHints = new ArrayList<>();
        List<String> theExamples = new ArrayList<>();
        for (String theSmell : theResult.getDetectedSmells().split(",\\s*")) {
            RefactoringRule theRule = theRulesBySmell.get(theSmell);
            String theTechnique = theRule != null ? theRule.getTechnique() : refactoringCatalog.getTechnique(theSmell);
            String theHint = refactoringCatalog.getHint(theSmell);
            String theExample = (theRule != null && theRule.getModernizedExample() != null && !theRule.getModernizedExample().isBlank())
                    ? theRule.getModernizedExample()
                    : refactoringCatalog.getExample(theSmell);
            if (theTechnique != null) {
                theTechniques.add(theSmell + " -> " + theTechnique);
            }
            if (theHint != null) {
                theHints.add(theHint);
            }
            if (theExample != null && !theExample.isBlank()) {
                theExamples.add("[" + theSmell + "]\n" + theExample);
            }
        }

        theResult.setSnippet(theSnippet);
        theResult.setSourceCodeSnapshot(theSnippet.getSourceCode());
        theResult.setSuggestedTechniques(theTechniques.isEmpty() ? "No refactoring needed" : String.join("; ", theTechniques));
        theResult.setModernizationHint(theHints.isEmpty() ? "Code looks clean." : String.join(" ", theHints));
        theResult.setModernizedExample(theExamples.isEmpty() ? "No refactoring needed." : String.join("\n\n", theExamples));
        theResult.setCreatedAt(LocalDateTime.now());
        theResult.setReviewStatus(ReviewStatus.PENDING);
        analysisResultDAO.save(theResult);
        String theEngineName = theResult.getEngineName();
        recordAnalysisMetric(theEngineName != null && !theEngineName.isBlank() ? theEngineName : theEngine.getEngineName());
        return theResult;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnalysisResult> findBySnippetId(int theSnippetId) {
        findSnippet(theSnippetId);
        return analysisResultDAO.findBySnippetId(theSnippetId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnalysisResult> findAll() {
        return analysisResultDAO.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnalysisResult> findByStatus(ReviewStatus theStatus) {
        return analysisResultDAO.findByStatus(theStatus);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AnalysisResultResponse> findPage(int page, int size, String status) {
        if (page < 0) {
            throw new InvalidRequestException("Sayfa numarası (page) 0 veya daha büyük olmalıdır.");
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("Sayfa boyutu (size) 1 ile 100 arasında olmalıdır.");
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new InvalidRequestException("Sayfa ofseti izin verilen sınırı aşıyor.");
        }
        ReviewStatus reviewStatus = null;
        if (status != null && !status.isBlank()) {
            try {
                reviewStatus = ReviewStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exc) {
                throw new InvalidRequestException("Geçersiz inceleme durumu: " + status + ". Geçerli değerler: PENDING, APPROVED, REJECTED");
            }
        }
        int offset = page * size;
        long totalElements = analysisResultDAO.count(reviewStatus);
        int totalPages = totalElements == 0 ? 0 : (int) ((totalElements + size - 1) / size);
        List<AnalysisResultResponse> content = analysisResultDAO.findPage(reviewStatus, offset, size)
                .stream()
                .map(AnalysisResultMapper::toResponse)
                .toList();
        return new PageResponse<>(content, page, size, totalElements, totalPages);
    }

    @Override
    @Transactional(readOnly = true)
    public AnalysisResultResponse findById(int theAnalysisId) {
        AnalysisResult theResult = analysisResultDAO.findById(theAnalysisId);
        if (theResult == null) {
            throw new AnalysisResultNotFoundException("Analiz sonucu bulunamadı - " + theAnalysisId);
        }
        return AnalysisResultMapper.toResponse(theResult);
    }

    @Override
    @Transactional(readOnly = true)
    public String exportMarkdown(int theAnalysisId, String format) {
        if (format != null && !format.isBlank()) {
            String normalizedFormat = format.trim().toLowerCase(Locale.ROOT);
            if (!"markdown".equals(normalizedFormat) && !"md".equals(normalizedFormat)) {
                throw new InvalidRequestException(
                        "Desteklenmeyen dışa aktarma biçimi: " + format + ". Geçerli değer: markdown");
            }
        }
        AnalysisResult theResult = analysisResultDAO.findByIdWithSnippet(theAnalysisId);
        if (theResult == null) {
            throw new AnalysisResultNotFoundException("Analiz sonucu bulunamadı - " + theAnalysisId);
        }

        CodeSnippet theSnippet = theResult.getSnippet();
        String title = theSnippet != null ? safeValue(theSnippet.getTitle()) : "-";
        String language = theSnippet != null ? safeValue(theSnippet.getLanguage()) : "-";
        String snippetId = theSnippet != null ? String.valueOf(theSnippet.getId()) : "-";
        String reviewStatus = theResult.getReviewStatus() != null ? theResult.getReviewStatus().name() : "PENDING";
        String diff = DiffUtil.unifiedDiff(theResult.getSourceCodeSnapshot(), theResult.getModernizedExample());

        StringBuilder md = new StringBuilder();
        md.append("# RefactorLab Analiz Raporu (#").append(theResult.getId()).append(")\n\n");
        md.append("- **Başlık:** ").append(title).append('\n');
        md.append("- **Dil:** ").append(language).append('\n');
        md.append("- **Kod Parçası ID:** ").append(snippetId).append('\n');
        md.append("- **Analiz Motoru:** ").append(safeValue(theResult.getEngineName())).append('\n');
        md.append("- **Oluşturulma:** ").append(theResult.getCreatedAt() != null ? theResult.getCreatedAt() : "-").append('\n');
        md.append("- **İnceleme Durumu:** ").append(reviewStatus).append('\n');
        if (theResult.getReviewedBy() != null && !theResult.getReviewedBy().isBlank()) {
            md.append("- **İnceleyen:** ").append(theResult.getReviewedBy()).append('\n');
        }
        if (theResult.getReviewedAt() != null) {
            md.append("- **İnceleme Tarihi:** ").append(theResult.getReviewedAt()).append('\n');
        }
        if (theResult.getReviewComment() != null && !theResult.getReviewComment().isBlank()) {
            md.append("- **İnceleme Notu:** ").append(theResult.getReviewComment()).append('\n');
        }

        md.append("\n## Tespit Edilen Kod Kokuları\n\n")
                .append(safeValue(theResult.getDetectedSmells())).append('\n');
        md.append("\n## Önerilen Refactoring Teknikleri\n\n")
                .append(safeValue(theResult.getSuggestedTechniques())).append('\n');
        md.append("\n## Big-O Karmaşıklık Tahmini\n\n");
        md.append("- **Önce:** ").append(safeValue(theResult.getComplexityBefore())).append('\n');
        md.append("- **Sonra:** ").append(safeValue(theResult.getComplexityAfter())).append('\n');
        md.append("\n## Modernizasyon İpucu\n\n")
                .append(safeValue(theResult.getModernizationHint())).append('\n');
        md.append("\n## Unified Diff\n\n```diff\n")
                .append(diff.isEmpty() ? "# Fark bulunamadı." : diff)
                .append("\n```\n");
        return md.toString();
    }

    @Override
    @Transactional
    public AnalysisResult review(int theAnalysisId, AnalysisReviewRequest theRequest, String theReviewerUsername) {
        if (theRequest == null || theRequest.status() == null || theRequest.status() == ReviewStatus.PENDING) {
            throw new InvalidRequestException("İnceleme durumu yalnızca APPROVED veya REJECTED olabilir");
        }
        AnalysisResult theResult = analysisResultDAO.findById(theAnalysisId);
        if (theResult == null) {
            throw new AnalysisResultNotFoundException("Analiz sonucu bulunamadı - " + theAnalysisId);
        }
        String theReviewer = theReviewerUsername;
        if (theReviewer == null || theReviewer.isBlank()) {
            Authentication theAuthentication = SecurityContextHolder.getContext().getAuthentication();
            if (theAuthentication != null) {
                theReviewer = theAuthentication.getName();
            }
        }
        if (theResult.getReviewStatus() != null && theResult.getReviewStatus() != ReviewStatus.PENDING) {
            throw new com.refactorlab.api.rest.AnalysisAlreadyReviewedException(
                    "Bu analiz zaten incelenmiş (" + theResult.getReviewStatus() + "); yalnızca PENDING analizler incelenebilir.");
        }
        String theOwner = theResult.getSnippet() != null ? theResult.getSnippet().getOwnerUsername() : null;
        if (theOwner != null && theOwner.equals(theReviewer)) {
            throw new com.refactorlab.api.rest.SnippetAccessDeniedException(
                    "Kendi kod parçanıza ait analizi onaylayamaz veya reddedemezsiniz.");
        }
        theResult.setReviewStatus(theRequest.status());
        theResult.setReviewedBy(theReviewer);
        theResult.setReviewedAt(LocalDateTime.now());
        theResult.setReviewComment(theRequest.comment());
        analysisResultDAO.update(theResult);
        Hibernate.initialize(theResult.getSnippet());
        return theResult;
    }

    private AnalysisResult buildUnsupportedLanguageResult(CodeSnippet theSnippet) {
        String theDisplayLanguage = (theSnippet.getLanguage() == null || theSnippet.getLanguage().isBlank())
                ? "Bilinmeyen"
                : theSnippet.getLanguage().trim();
        AnalysisResult theResult = new AnalysisResult();
        theResult.setSnippet(theSnippet);
        theResult.setSourceCodeSnapshot(theSnippet.getSourceCode());
        theResult.setEngineName("UnsupportedLanguage");
        theResult.setDetectedSmells("No obvious smell");
        theResult.setSuggestedTechniques("No refactoring needed");
        theResult.setModernizationHint("'" + theDisplayLanguage + "' dili kural tabanlı analiz motorları tarafından desteklenmiyor.");
        theResult.setModernizedExample("No refactoring needed.");
        theResult.setComplexityBefore("N/A");
        theResult.setComplexityAfter("N/A");
        theResult.setCreatedAt(LocalDateTime.now());
        theResult.setReviewStatus(ReviewStatus.PENDING);
        return theResult;
    }

    private void recordAnalysisMetric(String theEngineName) {
        String theTag = (theEngineName == null || theEngineName.isBlank()) ? "unknown" : theEngineName;
        meterRegistry.counter(METRIC_ANALYSIS_COUNT, "engine", theTag).increment();
    }

    private CodeSnippet findSnippet(int theSnippetId) {
        CodeSnippet theSnippet = codeSnippetDAO.findById(theSnippetId);
        if (theSnippet == null) {
            throw new CodeSnippetNotFoundException("Code snippet id not found - " + theSnippetId);
        }
        return theSnippet;
    }

    private static String safeValue(String value) {
        return (value == null || value.isBlank()) ? "-" : value;
    }
}
