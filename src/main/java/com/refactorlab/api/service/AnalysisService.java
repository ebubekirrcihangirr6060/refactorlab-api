package com.refactorlab.api.service;

import com.refactorlab.api.dto.AnalysisReviewRequest;
import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.ReviewStatus;

import java.util.List;

public interface AnalysisService {

    AnalysisResult analyzeSnippet(int theSnippetId);

    List<AnalysisResult> findBySnippetId(int theSnippetId);

    List<AnalysisResult> findAll();

    List<AnalysisResult> findByStatus(ReviewStatus theStatus);

    AnalysisResult review(int theAnalysisId, AnalysisReviewRequest theRequest, String theReviewerUsername);
}
