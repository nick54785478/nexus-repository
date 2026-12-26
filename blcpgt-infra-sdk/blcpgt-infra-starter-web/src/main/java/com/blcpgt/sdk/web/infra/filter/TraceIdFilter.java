package com.blcpgt.sdk.web.infra.filter;

import com.blcpgt.sdk.core.constant.TraceConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * HTTP 全鏈路追蹤碼過濾器 (Web SDK Inbound Filter)
 * <p>
 * <b>【架構定位】</b><br>
 * 作為 Servlet Web MVC 最外層請求入口（{@link Ordered#HIGHEST_PRECEDENCE}），
 * 統一完成以下全鏈路追蹤作業：
 * <ol>
 *   <li>優先讀取上游請求標頭（預設 {@value TraceConstants#TRACE_ID_HEADER}）；若未攜帶則自動產生 32 碼 UUID。</li>
 *   <li>將追蹤碼寫入 SLF4J {@link MDC}（鍵名 {@value TraceConstants#MDC_TRACE_ID_KEY}），
 *       供 Controller、Service、Kafka 與 RabbitMQ SDK 自動透傳至下游。</li>
 *   <li>視配置將追蹤碼同步回寫至 HTTP Response Header，便於呼叫端對照排查。</li>
 *   <li>於 {@code finally} 區塊確實清除 {@link MDC}，杜絕 Servlet 執行緒池複用造成追蹤碼汙染。</li>
 * </ol>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    private final String headerName;
    private final boolean writeResponseHeader;

    /**
     * 使用預設標準標頭 ({@value TraceConstants#TRACE_ID_HEADER}) 與回寫設定建立過濾器
     */
    public TraceIdFilter() {
        this(TraceConstants.TRACE_ID_HEADER, true);
    }

    /**
     * 以自訂標頭名稱與回寫設定建立過濾器
     *
     * @param headerName          HTTP 追蹤碼標頭名稱（若空白則退回預設 {@value TraceConstants#TRACE_ID_HEADER}）
     * @param writeResponseHeader 是否將追蹤碼回寫至 HTTP Response Header
     */
    public TraceIdFilter(String headerName, boolean writeResponseHeader) {
        this.headerName = (headerName != null && !headerName.isBlank())
                ? headerName.trim()
                : TraceConstants.TRACE_ID_HEADER;
        this.writeResponseHeader = writeResponseHeader;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String incomingTraceId = request.getHeader(headerName);
        String traceId = (incomingTraceId != null && !incomingTraceId.isBlank())
                ? incomingTraceId.trim()
                : TraceConstants.generateTraceId();

        MDC.put(TraceConstants.MDC_TRACE_ID_KEY, traceId);
        if (writeResponseHeader) {
            response.setHeader(headerName, traceId);
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TraceConstants.MDC_TRACE_ID_KEY);
        }
    }

    public String getHeaderName() {
        return headerName;
    }

    public boolean isWriteResponseHeader() {
        return writeResponseHeader;
    }
}
