package com.refactorlab.api.service;

import com.refactorlab.api.common.JavaCodeSmellEngine;
import com.refactorlab.api.common.RefactoringCatalog;
import com.refactorlab.api.common.SqlQuerySmellEngine;
import com.refactorlab.api.dao.AnalysisResultDAO;
import com.refactorlab.api.dao.CodeSnippetDAO;
import com.refactorlab.api.dao.RefactoringRuleDAO;
import com.refactorlab.api.dto.AnalysisResultResponse;
import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.CodeSnippet;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.entity.ReviewStatus;
import com.refactorlab.api.rest.InvalidRequestException;
import com.refactorlab.api.rest.SnippetAccessDeniedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalysisServiceImplTest {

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
        lenient().when(ruleDao.findAll()).thenReturn(List.of());
        service = new AnalysisServiceImpl(snippetDao, resultDao, ruleDao,
                List.of(new JavaCodeSmellEngine(), new SqlQuerySmellEngine()), catalog);
        loginAs("developer", "ROLE_VIEWER", "ROLE_DEVELOPER");
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(String username, String... roles) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, "x", AuthorityUtils.createAuthorityList(roles)));
    }

    private void snippet(String language, String code) {
        snippetOwnedBy("developer", language, code);
    }

    private void snippetOwnedBy(String owner, String language, String code) {
        CodeSnippet s = new CodeSnippet("t", language, code, "LOW", null);
        s.setId(1);
        s.setOwnerUsername(owner);
        when(snippetDao.findById(1)).thenReturn(s);
    }

    @Test
    void sqlSnippetGetsModernizedExampleFromCatalog() {
        snippet("SQL", "SELECT * FROM customer WHERE UPPER(name) LIKE '%ALI%' AND id IN (SELECT customer_id FROM orders)");

        AnalysisResult r = service.analyzeSnippet(1);

        assertThat(r.getDetectedSmells()).contains("Select Star");
        assertThat(r.getModernizedExample()).contains("[Select Star]").contains("Sonra");
        verify(resultDao).save(r);
    }

    @Test
    void javaSnippetGetsModernizedExample() {
        snippet("JAVA", "public double t(int a,int b,int c,int d,int e){ if (a > 100) { return a * 0.9; } return a; }");

        AnalysisResult r = service.analyzeSnippet(1);

        assertThat(r.getDetectedSmells()).isNotBlank();
        assertThat(r.getModernizedExample()).isNotBlank().isNotEqualTo("No refactoring needed.");
    }

    @Test
    void dbRuleExampleOverridesCatalogExample() {
        snippet("SQL", "SELECT * FROM customer WHERE id = 1");
        RefactoringRule rule = new RefactoringRule("Select Star", "SQL", "Select Only Needed Columns", "d", "CUSTOM EXAMPLE");
        when(ruleDao.findAll()).thenReturn(List.of(rule));

        AnalysisResult r = service.analyzeSnippet(1);

        assertThat(r.getModernizedExample()).contains("CUSTOM EXAMPLE");
    }

    @Test
    void cleanCodeHasNoExample() {
        snippet("SQL", "SELECT id FROM customer WHERE id = 1 LIMIT 1");

        AnalysisResult r = service.analyzeSnippet(1);

        assertThat(r.getModernizedExample()).isEqualTo("No refactoring needed.");
    }

    @Test
    void kotlinAndCsharpRouteToJavaEngine() {
        snippet("KOTLIN", "fun f(a: Int, b: Int, c: Int, d: Int, e: Int) { }");
        AnalysisResult kotlinResult = service.analyzeSnippet(1);
        assertThat(kotlinResult.getEngineName()).isEqualTo("JavaCodeSmellEngine");
        assertThat(kotlinResult.getDetectedSmells()).contains("Long Parameter List");

        snippet("CSHARP", "public void Run() { try { work(); } catch (Exception ex) { } }");
        AnalysisResult csharpResult = service.analyzeSnippet(1);
        assertThat(csharpResult.getEngineName()).isEqualTo("JavaCodeSmellEngine");
        assertThat(csharpResult.getDetectedSmells()).contains("Swallowed Exception");
    }

    @Test
    void jpqlRoutesToSqlEngine() {
        snippet("JPQL", "SELECT * FROM Order o");

        AnalysisResult result = service.analyzeSnippet(1);

        assertThat(result.getEngineName()).isEqualTo("SqlQuerySmellEngine");
        assertThat(result.getDetectedSmells()).contains("Select Star", "Missing Filter");
    }

    @Test
    void pythonReturnsSmellFreeUnsupportedResult() {
        snippet("PYTHON", "def process(a, b, c, d, e):\n    return 100");

        AnalysisResult result = service.analyzeSnippet(1);

        assertThat(result.getEngineName()).isEqualTo("UnsupportedLanguage");
        assertThat(result.getDetectedSmells()).isEqualTo("No obvious smell");
        assertThat(result.getSuggestedTechniques()).isEqualTo("No refactoring needed");
        assertThat(result.getModernizationHint()).contains("PYTHON").contains("desteklenmiyor");
        assertThat(result.getModernizedExample()).isEqualTo("No refactoring needed.");
        assertThat(result.getComplexityBefore()).isEqualTo("N/A");
        assertThat(result.getComplexityAfter()).isEqualTo("N/A");
        assertThat(result.getReviewStatus()).isEqualTo(ReviewStatus.PENDING);
        verify(resultDao).save(result);
    }

    @Test
    void catalogProvidesExampleForEverySmell() {
        RefactoringCatalog catalog = new RefactoringCatalog();
        catalog.loadCatalog();
        catalog.getEntries().keySet().forEach(smell -> assertThat(catalog.getExample(smell)).as(smell).isNotBlank());
        assertThat(catalog.getExample("Nope")).isNull();
    }

    @Test
    void developerCannotAnalyzeOthersSnippet() {
        loginAs("developer", "ROLE_VIEWER", "ROLE_DEVELOPER");
        snippetOwnedBy("other-dev", "SQL", "SELECT * FROM customer");

        assertThatThrownBy(() -> service.analyzeSnippet(1))
                .isInstanceOf(SnippetAccessDeniedException.class);
        verify(resultDao, never()).save(any());
    }

    @Test
    void developerCannotAnalyzeSnippetWithNullOwner() {
        loginAs("developer", "ROLE_VIEWER", "ROLE_DEVELOPER");
        snippetOwnedBy(null, "SQL", "SELECT * FROM customer");

        assertThatThrownBy(() -> service.analyzeSnippet(1))
                .isInstanceOf(SnippetAccessDeniedException.class);
        verify(resultDao, never()).save(any());
    }

    @Test
    void unauthenticatedUserCannotAnalyzeSnippet() {
        SecurityContextHolder.clearContext();
        snippetOwnedBy("developer", "SQL", "SELECT * FROM customer");

        assertThatThrownBy(() -> service.analyzeSnippet(1))
                .isInstanceOf(SnippetAccessDeniedException.class);
        verify(resultDao, never()).save(any());
    }

    @Test
    void reviewerCanAnalyzeOthersSnippet() {
        loginAs("reviewer", "ROLE_VIEWER", "ROLE_DEVELOPER", "ROLE_REVIEWER");
        snippetOwnedBy("other-dev", "SQL", "SELECT * FROM customer WHERE id = 1");

        AnalysisResult r = service.analyzeSnippet(1);

        assertThat(r.getDetectedSmells()).contains("Select Star");
        verify(resultDao).save(r);
    }

    @ParameterizedTest
    @CsvSource({
            "-1, 10",
            "0, 0",
            "0, 101"
    })
    void findPageRejectsInvalidPageAndSize(int page, int size) {
        assertThatThrownBy(() -> service.findPage(page, size, null))
                .isInstanceOf(InvalidRequestException.class);
        verify(resultDao, never()).count(any());
        verify(resultDao, never()).findPage(any(), anyInt(), anyInt());
    }

    @Test
    void findPageRejectsHugeOffset() {
        assertThatThrownBy(() -> service.findPage(Integer.MAX_VALUE, 100, null))
                .isInstanceOf(InvalidRequestException.class);
        verify(resultDao, never()).count(any());
        verify(resultDao, never()).findPage(any(), anyInt(), anyInt());
    }

    @Test
    void findPageRejectsInvalidStatus() {
        assertThatThrownBy(() -> service.findPage(0, 10, "UNKNOWN"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("PENDING, APPROVED, REJECTED");
        verify(resultDao, never()).count(any());
        verify(resultDao, never()).findPage(any(), anyInt(), anyInt());
    }

    @Test
    void findPageTrimsAndNormalizesStatusAndMapsResponse() {
        CodeSnippet s = new CodeSnippet("t", "JAVA", "int x = 1;", "LOW", null);
        s.setId(42);
        AnalysisResult result = new AnalysisResult();
        result.setId(7);
        result.setSnippet(s);
        result.setEngineName("JavaCodeSmellEngine");
        result.setReviewStatus(ReviewStatus.PENDING);

        when(resultDao.count(ReviewStatus.PENDING)).thenReturn(15L);
        when(resultDao.findPage(ReviewStatus.PENDING, 10, 10)).thenReturn(List.of(result));

        PageResponse<AnalysisResultResponse> page = service.findPage(1, 10, " pending ");

        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(10);
        assertThat(page.totalElements()).isEqualTo(15L);
        assertThat(page.totalPages()).isEqualTo(2);
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).id()).isEqualTo(7);
        assertThat(page.content().get(0).snippetId()).isEqualTo(42);
        verify(resultDao).count(eq(ReviewStatus.PENDING));
        verify(resultDao).findPage(eq(ReviewStatus.PENDING), eq(10), eq(10));
    }

    @Test
    void findPageWithBlankStatusPassesNullAndReturnsZeroPagesWhenEmpty() {
        when(resultDao.count(null)).thenReturn(0L);
        when(resultDao.findPage(null, 0, 10)).thenReturn(List.of());

        PageResponse<AnalysisResultResponse> page = service.findPage(0, 10, "  ");

        assertThat(page.totalPages()).isZero();
        assertThat(page.content()).isEmpty();
        verify(resultDao).count(isNull());
        verify(resultDao).findPage(isNull(), eq(0), eq(10));
    }
}
