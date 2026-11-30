package com.example.course.support;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 请求链路编号：生成规则、入站复用、非法入站值兜底、请求结束后清理。
 */
class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @Test
    void shouldGenerateTraceIdWhenHeaderMissing() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/courses");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        String traceId = response.getHeader(TraceIdFilter.HEADER);
        assertEquals(16, traceId.length(), "生成的编号固定 16 位，便于在日志里对齐");
    }

    @Test
    void shouldKeepValidIncomingTraceId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/courses");
        request.addHeader(TraceIdFilter.HEADER, "abc-123_XYZ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertEquals("abc-123_XYZ", response.getHeader(TraceIdFilter.HEADER));
    }

    /**
     * 入站编号带空格 / 换行时必须丢弃重生成：换行符会被写进日志，等于允许外部往日志里插内容。
     */
    @Test
    void shouldReplaceUnsafeIncomingTraceId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/courses");
        request.addHeader(TraceIdFilter.HEADER, "bad id\ninjected");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        String traceId = response.getHeader(TraceIdFilter.HEADER);
        assertNotEquals("bad id\ninjected", traceId);
        assertEquals(16, traceId.length());
    }

    @Test
    void shouldExposeTraceIdDuringRequestAndClearAfterwards() throws Exception {
        String[] seenInsideChain = new String[1];
        MockFilterChain chain = new MockFilterChain(new HttpServlet() {
            @Override
            protected void service(HttpServletRequest req, HttpServletResponse resp) {
                seenInsideChain[0] = MDC.get(TraceIdFilter.MDC_KEY);
            }
        });
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/courses");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(response.getHeader(TraceIdFilter.HEADER), seenInsideChain[0],
                "请求处理期间 MDC 里应能取到同一个编号");
        assertNull(MDC.get(TraceIdFilter.MDC_KEY), "请求结束必须清理 MDC，否则线程复用会串号");
    }
}
