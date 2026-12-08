package com.refactorlab.api.dao;

import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.ReviewStatus;

import java.util.List;
import java.util.Map;

public interface AnalysisResultDAO {

    void save(AnalysisResult theResult);

    AnalysisResult findById(int theId);

    List<AnalysisResult> findAll();

    List<AnalysisResult> findByStatus(ReviewStatus theStatus);

    List<AnalysisResult> findBySnippetId(int theSnippetId);

    void update(AnalysisResult theResult);

    int deleteBySnippetId(int theSnippetId);

    List<AnalysisResult> findPage(ReviewStatus theStatus, int offset, int limit);

    long count(ReviewStatus theStatus);

    AnalysisResult findByIdWithSnippet(int theId);

    Map<ReviewStatus, Long> countByReviewStatus();

    List<String> findAllDetectedSmells();
}
