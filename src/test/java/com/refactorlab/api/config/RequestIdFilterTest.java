package com.refactorlab.api.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void reusesValidIncomingRequestIdInMdcAndResponseHeaderAndClearsMdc() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/snippets");
        request.addHeader(RequestIdFilter.REQUEST_ID_HEADER, "  req-123_abc.42  ");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcInsideChain = new AtomicReference<>();

        FilterChain chain = (req, res) -> {
            mdcInsideChain.set(MDC.get(RequestIdFilter.MDC_KEY));
            assertThat(((HttpServletResponse) res).getHeader(RequestIdFilter.REQUEST_ID_HEADER))
                    .isEqualTo("req-123_abc.42");
        };

        filter.doFilter(request, response, chain);

        assertThat(mdcInsideChain.get()).isEqualTo("req-123_abc.42");
        assertThat(response.getHeader(RequestIdFilter.REQUEST_ID_HEADER)).isEqualTo("req-123_abc.42");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void generatesUuidWhenHeaderMissingOrBlank() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/snippets");
        request.addHeader(RequestIdFilter.REQUEST_ID_HEADER, "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcInsideChain = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> mdcInsideChain.set(MDC.get(RequestIdFilter.MDC_KEY)));

        String generated = response.getHeader(RequestIdFilter.REQUEST_ID_HEADER);
        assertThat(generated).isNotBlank();
        assertThat(UUID.fromString(generated)).isNotNull();
        assertThat(mdcInsideChain.get()).isEqualTo(generated);
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void replacesUnsafeOrOverlongHeaderWithGeneratedUuid() throws ServletException, IOException {
        for (String badHeader : new String[]{"bad\r\nInjected: true", "id with spaces", "a".repeat(65)}) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/snippets");
            request.addHeader(RequestIdFilter.REQUEST_ID_HEADER, badHeader);
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, (req, res) -> {
            });

            String generated = response.getHeader(RequestIdFilter.REQUEST_ID_HEADER);
            assertThat(generated).isNotEqualTo(badHeader);
            assertThat(UUID.fromString(generated)).isNotNull();
            assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
        }
    }

    @Test
    void clearsMdcEvenWhenFilterChainThrows() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/snippets");
        request.addHeader(RequestIdFilter.REQUEST_ID_HEADER, "req-err-1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> filter.doFilter(request, response, (req, res) -> {
            assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isEqualTo("req-err-1");
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
        assertThat(response.getHeader(RequestIdFilter.REQUEST_ID_HEADER)).isEqualTo("req-err-1");
    }
}
