package com.refactorlab.api.rest;

import com.refactorlab.api.dto.StatsResponse;
import com.refactorlab.api.security.RefactorLabSecurityErrorHandler;
import com.refactorlab.api.security.SecurityConfig;
import com.refactorlab.api.service.StatsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StatsRestController.class)
@Import({SecurityConfig.class, RefactorLabSecurityErrorHandler.class})
class StatsRestControllerSecurityTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    StatsService statsService;
    @MockitoBean
    DataSource dataSource;

    @Test
    void noCredentialsReturns401Json() throws Exception {
        mvc.perform(get("/api/stats"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        verifyNoInteractions(statsService);
    }

    @Test
    void nonViewerRoleReturns403Json() throws Exception {
        mvc.perform(get("/api/stats").with(user("other").roles("GUEST")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(statsService);
    }

    @Test
    void viewerGetsStatsSummary() throws Exception {
        StatsResponse stats = new StatsResponse(
                5L,
                3L,
                Map.of("JAVA", 3L, "SQL", 2L),
                Map.of("HIGH", 4L, "LOW", 1L),
                Map.of("PENDING", 2L, "APPROVED", 1L, "REJECTED", 0L),
                List.of(new StatsResponse.SmellCount("Select Star", 2L))
        );
        when(statsService.getStats()).thenReturn(stats);

        mvc.perform(get("/api/stats").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSnippets").value(5))
                .andExpect(jsonPath("$.totalAnalyses").value(3))
                .andExpect(jsonPath("$.snippetsByLanguage.JAVA").value(3))
                .andExpect(jsonPath("$.snippetsByComplexityLevel.HIGH").value(4))
                .andExpect(jsonPath("$.analysesByReviewStatus.PENDING").value(2))
                .andExpect(jsonPath("$.topDetectedSmells[0].smell").value("Select Star"))
                .andExpect(jsonPath("$.topDetectedSmells[0].count").value(2));

        verify(statsService).getStats();
    }
}
