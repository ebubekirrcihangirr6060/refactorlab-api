package com.refactorlab.api.rest;

import com.refactorlab.api.ai.AiModernizationResponse;
import com.refactorlab.api.ai.AiModernizationService;
import com.refactorlab.api.security.RefactorLabSecurityErrorHandler;
import com.refactorlab.api.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AiModernizationRestController.class)
@Import({SecurityConfig.class, RefactorLabSecurityErrorHandler.class})
class AiModernizationRestControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    AiModernizationService aiModernizationService;
    @MockitoBean
    DataSource dataSource;

    @Test
    void unauthenticatedReturns401Json() throws Exception {
        mvc.perform(post("/api/snippets/5/ai-modernization"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        verifyNoInteractions(aiModernizationService);
    }

    @Test
    void viewerCannotModernize403() throws Exception {
        mvc.perform(post("/api/snippets/5/ai-modernization").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(aiModernizationService);
    }

    @Test
    void developerDefaultPersistFalseOmitsAnalysisId() throws Exception {
        when(aiModernizationService.modernize(5, false)).thenReturn(new AiModernizationResponse(
                5,
                true,
                "gemini-2.5-flash",
                List.of("Koku: Select Star"),
                "Select Star",
                "SELECT id FROM customer;",
                "Kolonlar secildi.",
                "O(n)",
                "O(log n)"
        ));

        mvc.perform(post("/api/snippets/5/ai-modernization").with(user("developer").roles("VIEWER", "DEVELOPER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snippetId").value(5))
                .andExpect(jsonPath("$.aiUsed").value(true))
                .andExpect(jsonPath("$.analysisId").doesNotExist());

        verify(aiModernizationService).modernize(5, false);
    }

    @Test
    void developerPersistTrueIncludesAnalysisId() throws Exception {
        when(aiModernizationService.modernize(5, true)).thenReturn(new AiModernizationResponse(
                5,
                true,
                "gemini-2.5-flash",
                List.of("Koku: Select Star"),
                "Select Star",
                "SELECT id FROM customer;",
                "Kolonlar secildi.",
                "O(n)",
                "O(log n)",
                77
        ));

        mvc.perform(post("/api/snippets/5/ai-modernization?persist=true")
                        .with(user("developer").roles("VIEWER", "DEVELOPER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snippetId").value(5))
                .andExpect(jsonPath("$.analysisId").value(77));

        verify(aiModernizationService).modernize(5, true);
    }
}
