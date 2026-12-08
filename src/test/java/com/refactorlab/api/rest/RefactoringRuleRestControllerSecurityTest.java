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
    void invalidPageParamsReturn400() throws Exception {
        when(refactoringRuleService.findPage(anyInt(), anyInt(), any()))
                .thenThrow(new InvalidRequestException("invalid page"));

        mvc.perform(get("/api/rules?page=-1").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
