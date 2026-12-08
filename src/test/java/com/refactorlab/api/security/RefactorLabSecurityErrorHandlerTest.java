package com.refactorlab.api.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class RefactorLabSecurityErrorHandlerTest {

    private RefactorLabSecurityErrorHandler handler;
    private JsonMapper jsonMapper;

    @BeforeEach
    void setUp() {
        jsonMapper = JsonMapper.builder().build();
        handler = new RefactorLabSecurityErrorHandler(jsonMapper);
    }

    @Test
    void commenceWithoutXhrHeaderSetsWwwAuthenticateAndReturns401Json() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/snippets");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.commence(request, response, new BadCredentialsException("Bad credentials"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Basic realm=\"RefactorLab\"");
        assertThat(response.getContentType()).startsWith("application/json");
        JsonNode body = jsonMapper.readTree(response.getContentAsString());
        assertThat(body.get("status").asInt()).isEqualTo(401);
        assertThat(body.get("message").asText()).isNotBlank();
    }

    @Test
    void commenceWithXhrHeaderSkipsWwwAuthenticateAndReturns401Json() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/snippets");
        request.addHeader("X-Requested-With", "xmlhttprequest");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.commence(request, response, new BadCredentialsException("Bad credentials"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("WWW-Authenticate")).isNull();
        assertThat(response.getContentType()).startsWith("application/json");
        JsonNode body = jsonMapper.readTree(response.getContentAsString());
        assertThat(body.get("status").asInt()).isEqualTo(401);
        assertThat(body.get("message").asText()).isNotBlank();
    }

    @Test
    void handleReturns403Json() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/api/analyses/1/review");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.handle(request, response, new AccessDeniedException("Forbidden"));

        assertThat(response.getStatus()).isEqualTo(403);
        JsonNode body = jsonMapper.readTree(response.getContentAsString());
        assertThat(body.get("status").asInt()).isEqualTo(403);
        assertThat(body.get("message").asText()).contains("PATCH").contains("/api/analyses/1/review");
    }
}
