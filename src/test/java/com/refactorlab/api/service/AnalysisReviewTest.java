package com.refactorlab.api.service;

import com.refactorlab.api.common.JavaCodeSmellEngine;
import com.refactorlab.api.common.RefactoringCatalog;
import com.refactorlab.api.common.SqlQuerySmellEngine;
import com.refactorlab.api.dao.AnalysisResultDAO;
import com.refactorlab.api.dao.CodeSnippetDAO;
import com.refactorlab.api.dao.RefactoringRuleDAO;
import com.refactorlab.api.dto.AnalysisReviewRequest;
import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.ReviewStatus;
import com.refactorlab.api.rest.AnalysisResultNotFoundException;
import com.refactorlab.api.rest.InvalidRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalysisReviewTest {

    @Mock
    CodeSnippetDAO snippetDao;
    @Mock
    AnalysisResultDAO resultDao;
    @Mock
    RefactoringRuleDAO ruleDao;

    AnalysisServiceImpl service;

    @BeforeEach
    void setUp() {
        RefactoringCatalog catalog = new RefactoringCatalog();
        catalog.loadCatalog();
        service = new AnalysisServiceImpl(snippetDao, resultDao, ruleDao,
                List.of(new JavaCodeSmellEngine(), new SqlQuerySmellEngine()), catalog);
    }

    @Test
    void approveSetsStatusReviewerTimeAndComment() {
        AnalysisResult existing = new AnalysisResult();
        existing.setId(10);
        when(resultDao.findById(10)).thenReturn(existing);

        LocalDateTime before = LocalDateTime.now();
        AnalysisResult updated = service.review(10, new AnalysisReviewRequest(ReviewStatus.APPROVED, "Uygun"), "reviewer1");
        LocalDateTime after = LocalDateTime.now();

        assertThat(updated.getReviewStatus()).isEqualTo(ReviewStatus.APPROVED);
        assertThat(updated.getReviewedBy()).isEqualTo("reviewer1");
        assertThat(updated.getReviewComment()).isEqualTo("Uygun");
        assertThat(updated.getReviewedAt()).isNotNull().isBetween(before, after);
        verify(resultDao).update(existing);
    }

    @Test
    void pendingStatusThrowsInvalidRequestException() {
        assertThatThrownBy(() -> service.review(10, new AnalysisReviewRequest(ReviewStatus.PENDING, "Beklemede"), "reviewer1"))
                .isInstanceOf(InvalidRequestException.class);
        verify(resultDao, never()).update(any());
    }

    @Test
    void unknownIdThrowsAnalysisResultNotFoundException() {
        when(resultDao.findById(999)).thenReturn(null);

        assertThatThrownBy(() -> service.review(999, new AnalysisReviewRequest(ReviewStatus.REJECTED, "Reddedildi"), "reviewer1"))
                .isInstanceOf(AnalysisResultNotFoundException.class);
        verify(resultDao, never()).update(any());
    }
}
