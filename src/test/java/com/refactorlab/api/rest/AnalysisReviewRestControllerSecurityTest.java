package com.refactorlab.api.rest;

import com.refactorlab.api.dto.AnalysisResultResponse;
import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.entity.ReviewStatus;
import com.refactorlab.api.security.RefactorLabSecurityErrorHandler;
import com.refactorlab.api.security.SecurityConfig;
import com.refactorlab.api.service.AnalysisService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AnalysisReviewRestController.class)
@Import({SecurityConfig.class, RefactorLabSecurityErrorHandler.class})
class AnalysisReviewRestControllerSecurityTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    AnalysisService analysisService;
    @MockitoBean
    DataSource dataSource;

    @Test
    void noCredentialsReturns401Json() throws Exception {
        mvc.perform(get("/api/analyses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void listReturnsPageShapeWithDefaultParams() throws Exception {
        AnalysisResultResponse item = new AnalysisResultResponse(
                9, 5, "JavaCodeSmellEngine", "N+1", "JOIN FETCH",
                "hint", "example", "O(n^2)", "O(n)",
                LocalDateTime.now(), ReviewStatus.PENDING, null, null, null);
        when(analysisService.findPage(0, 10, null))
                .thenReturn(new PageResponse<>(List.of(item), 0, 10, 1, 1));

        mvc.perform(get("/api/analyses").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].id").value(9))
                .andExpect(jsonPath("$.content[0].snippetId").value(5))
                .andExpect(jsonPath("$.content[0].snippet").doesNotExist())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        verify(analysisService).findPage(0, 10, null);
    }

    @Test
    void listForwardsPageSizeAndStatusParams() throws Exception {
        when(analysisService.findPage(1, 5, "PENDING"))
                .thenReturn(new PageResponse<>(List.of(), 1, 5, 0, 0));

        mvc.perform(get("/api/analyses?page=1&size=5&status=PENDING").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5));

        verify(analysisService).findPage(1, 5, "PENDING");
    }

    @Test
    void invalidPageParamsOrStatusReturn400() throws Exception {
        when(analysisService.findPage(anyInt(), anyInt(), any()))
                .thenThrow(new InvalidRequestException("invalid request"));

        mvc.perform(get("/api/analyses?size=101").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void getSingleAnalysisRequiresAuthAndReturnsDtoForViewer() throws Exception {
        mvc.perform(get("/api/analyses/9"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        verifyNoInteractions(analysisService);

        AnalysisResultResponse item = new AnalysisResultResponse(
                9, 5, "SqlQuerySmellEngine", "Select Star", "Select Only Needed Columns",
                "hint", "SELECT id FROM t;", "O(n)", "O(log n)",
                LocalDateTime.now(), ReviewStatus.PENDING, null, null, null,
                "SELECT * FROM t;", "--- before\n+++ after\n@@ -1,1 +1,1 @@\n-SELECT * FROM t;\n+SELECT id FROM t;");
        when(analysisService.findById(9)).thenReturn(item);

        mvc.perform(get("/api/analyses/9").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.snippetId").value(5))
                .andExpect(jsonPath("$.unifiedDiff").value(containsString("+SELECT id FROM t;")));

        verify(analysisService).findById(9);
    }

    @Test
    void getSingleAnalysisMissingReturns404() throws Exception {
        when(analysisService.findById(999)).thenThrow(new AnalysisResultNotFoundException("Analiz sonucu bulunamadı - 999"));

        mvc.perform(get("/api/analyses/999").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void exportAnalysisRequiresAuthAndReturnsMarkdownAttachmentForViewer() throws Exception {
        mvc.perform(get("/api/analyses/9/export"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        verifyNoInteractions(analysisService);

        when(analysisService.exportMarkdown(9, "markdown"))
                .thenReturn("# RefactorLab Analiz Raporu (#9)\n\n```diff\n-old\n+new\n```\n");

        mvc.perform(get("/api/analyses/9/export").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("text/markdown")))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("analysis-9.md")))
                .andExpect(content().string(containsString("```diff")));

        verify(analysisService).exportMarkdown(9, "markdown");
    }

    @Test
    void exportAnalysisReturns400OnUnsupportedFormatAnd404WhenMissing() throws Exception {
        when(analysisService.exportMarkdown(9, "pdf"))
                .thenThrow(new InvalidRequestException("Desteklenmeyen dışa aktarma biçimi: pdf"));

        mvc.perform(get("/api/analyses/9/export?format=pdf").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        when(analysisService.exportMarkdown(999, "markdown"))
                .thenThrow(new AnalysisResultNotFoundException("Analiz sonucu bulunamadı - 999"));

        mvc.perform(get("/api/analyses/999/export").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
