package com.refactorlab.api.security;

import com.refactorlab.api.rest.CodeSnippetRestController;
import com.refactorlab.api.service.AnalysisService;
import com.refactorlab.api.service.CodeSnippetService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CodeSnippetRestController.class)
@Import({SecurityConfig.class, RefactorLabSecurityErrorHandler.class})
class WebUiSecurityTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    CodeSnippetService snippetService;
    @MockitoBean
    AnalysisService analysisService;
    @MockitoBean
    DataSource dataSource;

    @Test
    void staticUiAssetsArePermittedWithoutAuthentication() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
        mvc.perform(get("/index.html")).andExpect(status().isOk());
        mvc.perform(get("/app.js")).andExpect(status().isOk());
        mvc.perform(get("/style.css")).andExpect(status().isOk());
        mvc.perform(get("/favicon.ico")).andExpect(status().isNotFound());
    }

    @Test
    void nonGetRequestToStaticIndexRequiresAuth() throws Exception {
        mvc.perform(post("/index.html"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void apiWithoutAuthSendsWwwAuthenticateForStandardClients() throws Exception {
        mvc.perform(get("/api/snippets"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Basic realm=\"RefactorLab\""))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void apiWithoutAuthOmitsWwwAuthenticateForXhrRequests() throws Exception {
        mvc.perform(get("/api/snippets").header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(jsonPath("$.status").value(401));
    }
}
