package com.refactorlab.api.rest;

import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.CodeSnippet;
import com.refactorlab.api.security.RefactorLabSecurityErrorHandler;
import com.refactorlab.api.security.SecurityConfig;
import com.refactorlab.api.service.AnalysisService;
import com.refactorlab.api.service.CodeSnippetService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CodeSnippetRestController.class)
@Import({SecurityConfig.class, RefactorLabSecurityErrorHandler.class})
class CodeSnippetRestControllerSecurityTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    CodeSnippetService snippetService;
    @MockitoBean
    AnalysisService analysisService;
    @MockitoBean
    DataSource dataSource;

    @Test
    void noCredentialsReturns401Json() throws Exception {
        mvc.perform(get("/api/snippets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void viewerCannotPost403() throws Exception {
        mvc.perform(post("/api/snippets").with(user("viewer").roles("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"t\",\"language\":\"JAVA\",\"sourceCode\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void developerPatchingOthersSnippetGets403FromOwnershipCheck() throws Exception {
        when(snippetService.patch(anyInt(), anyMap())).thenThrow(new SnippetAccessDeniedException("not yours"));
        mvc.perform(patch("/api/snippets/1").with(user("developer").roles("VIEWER", "DEVELOPER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("not yours"));
    }

    @Test
    void listReturnsPageShape() throws Exception {
        when(snippetService.findPage(anyInt(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0));
        mvc.perform(get("/api/snippets").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void invalidSortReturns400() throws Exception {
        when(snippetService.findPage(anyInt(), anyInt(), any(), any(), any(), any(), any()))
                .thenThrow(new InvalidRequestException("bad sort"));
        mvc.perform(get("/api/snippets?sort=password").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void postWithInvalidBodyReturns400() throws Exception {
        mvc.perform(post("/api/snippets").with(user("developer").roles("VIEWER", "DEVELOPER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"language\":\"COBOL\",\"sourceCode\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }

    private AnalysisResult analysisFor(int snippetId) {
        CodeSnippet snippet = new CodeSnippet("T", "JAVA", "x", "LOW", null);
        snippet.setId(snippetId);
        AnalysisResult a = new AnalysisResult();
        a.setId(9);
        a.setSnippet(snippet);
        a.setEngineName("JavaCodeSmellEngine");
        return a;
    }

    @Test
    void analyzeReturnsSnippetIdAndNoNestedSnippet() throws Exception {
        when(analysisService.analyzeSnippet(5)).thenReturn(analysisFor(5));
        mvc.perform(post("/api/snippets/5/analyses").with(user("developer").roles("VIEWER", "DEVELOPER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.snippetId").value(5))
                .andExpect(jsonPath("$.snippet").doesNotExist());
    }

    @Test
    void analysisHistoryReturnsSnippetIdAndNoNestedSnippet() throws Exception {
        when(analysisService.findBySnippetId(5)).thenReturn(List.of(analysisFor(5)));
        mvc.perform(get("/api/snippets/5/analyses").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].snippetId").value(5))
                .andExpect(jsonPath("$[0].snippet").doesNotExist());
    }
}
