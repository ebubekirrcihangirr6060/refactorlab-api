package com.refactorlab.api.service;

import com.refactorlab.api.common.JavaCodeSmellEngine;
import com.refactorlab.api.common.RefactoringCatalog;
import com.refactorlab.api.common.SqlQuerySmellEngine;
import com.refactorlab.api.dao.AnalysisResultDAO;
import com.refactorlab.api.dao.CodeSnippetDAO;
import com.refactorlab.api.dao.RefactoringRuleDAO;
import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.CodeSnippet;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.rest.SnippetAccessDeniedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
                new JavaCodeSmellEngine(), new SqlQuerySmellEngine(), catalog);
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
}
