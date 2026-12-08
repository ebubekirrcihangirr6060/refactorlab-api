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
import com.refactorlab.api.rest.AnalysisResultNotFoundException;
import com.refactorlab.api.rest.InvalidRequestException;
import com.refactorlab.api.rest.SnippetAccessDeniedException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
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
    SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        RefactoringCatalog catalog = new RefactoringCatalog();
        catalog.loadCatalog();
        lenient().when(ruleDao.findAll()).thenReturn(List.of());
        meterRegistry = new SimpleMeterRegistry();
        service = new AnalysisServiceImpl(snippetDao, resultDao, ruleDao,
                List.of(new JavaCodeSmellEngine(), new SqlQuerySmellEngine()), catalog, meterRegistry);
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
        assertThat(r.getSourceCodeSnapshot())
                .isEqualTo("SELECT * FROM customer WHERE UPPER(name) LIKE '%ALI%' AND id IN (SELECT customer_id FROM orders)");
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
        assertThat(result.getSourceCodeSnapshot()).isEqualTo("def process(a, b, c, d, e):\n    return 100");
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

    @Test
    void findByIdReturnsMappedResponseWithUnifiedDiff() {
        CodeSnippet s = new CodeSnippet("Select star", "SQL", "SELECT * FROM customer;", "LOW", null);
        s.setId(42);
        AnalysisResult result = new AnalysisResult();
        result.setId(7);
        result.setSnippet(s);
        result.setEngineName("SqlQuerySmellEngine");
        result.setSourceCodeSnapshot("SELECT * FROM customer;");
        result.setModernizedExample("SELECT id FROM customer;");

        when(resultDao.findById(7)).thenReturn(result);

        AnalysisResultResponse response = service.findById(7);

        assertThat(response.id()).isEqualTo(7);
        assertThat(response.snippetId()).isEqualTo(42);
        assertThat(response.sourceCodeSnapshot()).isEqualTo("SELECT * FROM customer;");
        assertThat(response.unifiedDiff())
                .contains("-SELECT * FROM customer;")
                .contains("+SELECT id FROM customer;");
    }

    @Test
    void findByIdThrowsWhenMissing() {
        when(resultDao.findById(999)).thenReturn(null);

        assertThatThrownBy(() -> service.findById(999))
                .isInstanceOf(AnalysisResultNotFoundException.class);
    }

    @Test
    void exportMarkdownBuildsReportWithMetadataAndDiffBlock() {
        CodeSnippet s = new CodeSnippet("Customer query", "SQL", "SELECT * FROM customer;", "MEDIUM", null);
        s.setId(12);
        AnalysisResult result = new AnalysisResult();
        result.setId(7);
        result.setSnippet(s);
        result.setEngineName("SqlQuerySmellEngine");
        result.setDetectedSmells("Select Star");
        result.setSuggestedTechniques("Select Star -> Select Only Needed Columns");
        result.setComplexityBefore("O(n)");
        result.setComplexityAfter("O(log n)");
        result.setModernizationHint("Yalnızca gerekli kolonları seçin.");
        result.setSourceCodeSnapshot("SELECT * FROM customer;");
        result.setModernizedExample("SELECT id, name FROM customer;");
        result.setReviewStatus(ReviewStatus.APPROVED);
        result.setReviewedBy("reviewer");

        when(resultDao.findByIdWithSnippet(7)).thenReturn(result);

        String markdown = service.exportMarkdown(7, "markdown");

        assertThat(markdown)
                .contains("Customer query")
                .contains("SQL")
                .contains("Select Star")
                .contains("Select Star -> Select Only Needed Columns")
                .contains("O(n)")
                .contains("O(log n)")
                .contains("APPROVED")
                .contains("```diff")
                .contains("-SELECT * FROM customer;")
                .contains("+SELECT id, name FROM customer;");
    }

    @Test
    void exportMarkdownHandlesMissingSnapshotWithPlaceholderDiffBlock() {
        CodeSnippet s = new CodeSnippet("Legacy", "JAVA", "int x = 1;", "LOW", null);
        s.setId(1);
        AnalysisResult result = new AnalysisResult();
        result.setId(8);
        result.setSnippet(s);
        result.setModernizedExample("int x = 1;");
        result.setReviewStatus(ReviewStatus.PENDING);

        when(resultDao.findByIdWithSnippet(8)).thenReturn(result);

        String markdown = service.exportMarkdown(8, null);

        assertThat(markdown).contains("```diff").contains("# Fark bulunamadı.");
    }

    @Test
    void exportMarkdownRejectsUnsupportedFormatAndMissingAnalysis() {
        assertThatThrownBy(() -> service.exportMarkdown(7, "pdf"))
                .isInstanceOf(InvalidRequestException.class);
        verify(resultDao, never()).findByIdWithSnippet(anyInt());

        when(resultDao.findByIdWithSnippet(999)).thenReturn(null);
        assertThatThrownBy(() -> service.exportMarkdown(999, "markdown"))
                .isInstanceOf(AnalysisResultNotFoundException.class);
    }

    @Test
    void recordsAnalysisCountMetricTaggedByEngine() {
        snippet("SQL", "SELECT * FROM customer WHERE id = 1");
        service.analyzeSnippet(1);

        snippet("JAVA", "int x = 1;");
        service.analyzeSnippet(1);

        snippet("PYTHON", "x = 1");
        service.analyzeSnippet(1);

        assertThat(meterRegistry.get(AnalysisServiceImpl.METRIC_ANALYSIS_COUNT)
                .tag("engine", "SqlQuerySmellEngine").counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.get(AnalysisServiceImpl.METRIC_ANALYSIS_COUNT)
                .tag("engine", "JavaCodeSmellEngine").counter().count()).isEqualTo(1.0);
        assertThat(meterRegistry.get(AnalysisServiceImpl.METRIC_ANALYSIS_COUNT)
                .tag("engine", "UnsupportedLanguage").counter().count()).isEqualTo(1.0);
    }

    @Test
    void doesNotRecordAnalysisMetricWhenAccessDenied() {
        loginAs("developer", "ROLE_VIEWER", "ROLE_DEVELOPER");
        snippetOwnedBy("other-dev", "SQL", "SELECT * FROM customer");

        assertThatThrownBy(() -> service.analyzeSnippet(1))
                .isInstanceOf(SnippetAccessDeniedException.class);
        assertThat(meterRegistry.find(AnalysisServiceImpl.METRIC_ANALYSIS_COUNT).counters()).isEmpty();
    }
}
