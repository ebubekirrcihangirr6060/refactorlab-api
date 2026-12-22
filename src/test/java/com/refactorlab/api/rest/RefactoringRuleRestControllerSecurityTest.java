package com.refactorlab.api.rest;

import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.security.RefactorLabSecurityErrorHandler;
import com.refactorlab.api.security.SecurityConfig;
import com.refactorlab.api.service.RefactoringRuleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RefactoringRuleRestController.class)
@Import({SecurityConfig.class, RefactorLabSecurityErrorHandler.class})
class RefactoringRuleRestControllerSecurityTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    RefactoringRuleService refactoringRuleService;
    @MockitoBean
    DataSource dataSource;

    @Test
    void noCredentialsReturns401Json() throws Exception {
        mvc.perform(get("/api/rules"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void listReturnsPageShapeWithDefaultParams() throws Exception {
        RefactoringRule rule = new RefactoringRule("Long Method", "Bloaters", "Extract Method", "desc");
        rule.setId(1);
        when(refactoringRuleService.findPage(0, 10, null))
                .thenReturn(new PageResponse<>(List.of(rule), 0, 10, 1, 1));

        mvc.perform(get("/api/rules").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].smellName").value("Long Method"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        verify(refactoringRuleService).findPage(0, 10, null);
    }

    @Test
    void listForwardsPageSizeAndCategoryParams() throws Exception {
        when(refactoringRuleService.findPage(2, 20, "Bloaters"))
                .thenReturn(new PageResponse<>(List.of(), 2, 20, 0, 0));

        mvc.perform(get("/api/rules?page=2&size=20&category=Bloaters").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(20));

        verify(refactoringRuleService).findPage(2, 20, "Bloaters");
    }

    @Test
    void createReturns201WithLocationAndIgnoresClientId() throws Exception {
        when(refactoringRuleService.save(any())).thenAnswer(invocation -> {
            RefactoringRule rule = invocation.getArgument(0);
            org.assertj.core.api.Assertions.assertThat(rule.getId()).isZero();
            rule.setId(7);
            return rule;
        });

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/rules")
                        .with(user("reviewer").roles("REVIEWER"))
                        .contentType("application/json")
                        .content("{\"id\":99,\"smellName\":\"S\",\"category\":\"C\",\"technique\":\"T\"}"))
                .andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Location", "/api/rules/7"))
                .andExpect(jsonPath("$.id").value(7));
    }

    @Test
    void concurrentDuplicateReturns409AndOtherViolationsStay400() throws Exception {
        when(refactoringRuleService.save(any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("x", new java.sql.SQLException(
                        "Duplicate entry 'S' for key 'refactoring_rule.uk_refactoring_rule_smell_name'")))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("x",
                        new java.sql.SQLException("Data too long for column 'category'")));
        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/rules")
                .with(user("reviewer").roles("REVIEWER"))
                .contentType("application/json")
                .content("{\"smellName\":\"S\",\"category\":\"C\",\"technique\":\"T\"}");

        mvc.perform(request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A rule with this smellName already exists"));
        mvc.perform(request).andExpect(status().isBadRequest());
    }

    @Test
    void duplicateSmellNameReturns409() throws Exception {
        when(refactoringRuleService.save(any()))
                .thenThrow(new com.refactorlab.api.rest.DuplicateSmellNameException("A rule for smell 'S' already exists"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/rules")
                        .with(user("reviewer").roles("REVIEWER"))
                        .contentType("application/json")
                        .content("{\"smellName\":\"S\",\"category\":\"C\",\"technique\":\"T\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidPageParamsReturn400() throws Exception {
        when(refactoringRuleService.findPage(anyInt(), anyInt(), any()))
                .thenThrow(new InvalidRequestException("invalid page"));

        mvc.perform(get("/api/rules?page=-1").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
