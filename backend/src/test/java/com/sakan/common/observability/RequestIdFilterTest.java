package com.sakan.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import com.sakan.support.tags.UnitTest;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@UnitTest
class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void generatesAndReturnsRequestIdAndKeepsItInMdcDuringTheRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/properties");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] idSeenByRequest = new String[1];

        filter.doFilter(request, response, (servletRequest, servletResponse) ->
                idSeenByRequest[0] = MDC.get(RequestIdFilter.MDC_KEY));

        assertThat(idSeenByRequest[0]).isNotBlank();
        assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).isEqualTo(idSeenByRequest[0]);
        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_OK);
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void acceptsSafeIncomingRequestIdAndReplacesUnsafeValues() throws Exception {
        MockHttpServletRequest acceptedRequest = new MockHttpServletRequest("GET", "/api/properties");
        acceptedRequest.addHeader(RequestIdFilter.HEADER_NAME, "client-trace-123");
        MockHttpServletResponse acceptedResponse = new MockHttpServletResponse();

        filter.doFilter(acceptedRequest, acceptedResponse, (request, response) ->
                assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isEqualTo("client-trace-123"));

        MockHttpServletRequest unsafeRequest = new MockHttpServletRequest("GET", "/api/properties");
        unsafeRequest.addHeader(RequestIdFilter.HEADER_NAME, "bad\nforged-log-entry");
        MockHttpServletResponse unsafeResponse = new MockHttpServletResponse();

        filter.doFilter(unsafeRequest, unsafeResponse, (request, response) ->
                assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNotEqualTo("bad\nforged-log-entry"));

        assertThat(acceptedResponse.getHeader(RequestIdFilter.HEADER_NAME)).isEqualTo("client-trace-123");
        assertThat(unsafeResponse.getHeader(RequestIdFilter.HEADER_NAME)).isNotEqualTo("bad\nforged-log-entry");
    }
}
