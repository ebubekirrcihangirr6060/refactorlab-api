package com.refactorlab.api.service;

import com.refactorlab.api.common.AnalysisEngine;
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

    private final CodeSnippetDAO codeSnippetDAO;
    private final AnalysisResultDAO analysisResultDAO;
    private final RefactoringRuleDAO refactoringRuleDAO;
    private final List<AnalysisEngine> analysisEngines;
    private final RefactoringCatalog refactoringCatalog;

    public AnalysisServiceImpl(CodeSnippetDAO theCodeSnippetDAO,
                               AnalysisResultDAO theAnalysisResultDAO,
                               RefactoringRuleDAO theRefactoringRuleDAO,
                               List<AnalysisEngine> theAnalysisEngines,
                               @Lazy RefactoringCatalog theRefactoringCatalog) {                  // @Lazy -> ilk kullanımda oluşur
        codeSnippetDAO = theCodeSnippetDAO;
        analysisResultDAO = theAnalysisResultDAO;
        refactoringRuleDAO = theRefactoringRuleDAO;
        analysisEngines = theAnalysisEngines == null ? List.of() : List.copyOf(theAnalysisEngines);
        refactoringCatalog = theRefactoringCatalog;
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
        theResult.setSuggestedTechniques(theTechniques.isEmpty() ? "No refactoring needed" : String.join("; ", theTechniques));
        theResult.setModernizationHint(theHints.isEmpty() ? "Code looks clean." : String.join(" ", theHints));
        theResult.setModernizedExample(theExamples.isEmpty() ? "No refactoring needed." : String.join("\n\n", theExamples));
        theResult.setCreatedAt(LocalDateTime.now());
        theResult.setReviewStatus(ReviewStatus.PENDING);
        analysisResultDAO.save(theResult);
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
        theResult.setReviewStatus(theRequest.status());
        theResult.setReviewedBy(theReviewer);
        theResult.setReviewedAt(LocalDateTime.now());
        theResult.setReviewComment(theRequest.comment());
        analysisResultDAO.update(theResult);
        return theResult;
    }

    private AnalysisResult buildUnsupportedLanguageResult(CodeSnippet theSnippet) {
        String theDisplayLanguage = (theSnippet.getLanguage() == null || theSnippet.getLanguage().isBlank())
                ? "Bilinmeyen"
                : theSnippet.getLanguage().trim();
        AnalysisResult theResult = new AnalysisResult();
        theResult.setSnippet(theSnippet);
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

    private CodeSnippet findSnippet(int theSnippetId) {
        CodeSnippet theSnippet = codeSnippetDAO.findById(theSnippetId);
        if (theSnippet == null) {
            throw new CodeSnippetNotFoundException("Code snippet id not found - " + theSnippetId);
        }
        return theSnippet;
    }
}
