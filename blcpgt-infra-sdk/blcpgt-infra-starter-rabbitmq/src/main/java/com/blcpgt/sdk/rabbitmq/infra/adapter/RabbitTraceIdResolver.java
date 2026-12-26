package com.blcpgt.sdk.rabbitmq.infra.adapter;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.contract.DelayTaskEnvelope;
import org.slf4j.MDC;

/**
 * RabbitMQ 發布端全鏈路追蹤碼解析工具（雙協議共用）
 * <p>
 * <b>【架構定位】</b><br>
 * 放置於 {@code infra/adapter/} 層級，供 {@code amqp091/} 與 {@code amqp10/} 之延遲／即時發布器共用，
 * 消除重複程式碼並確保全模組擁有一致的三層追蹤碼解析優先順序：
 * <ol>
 *   <li>{@code MDC.get("traceId")}：優先繼承上游 HTTP {@code TraceIdFilter} 或上游 MQ Consumer 注入之追蹤碼。</li>
 *   <li>{@code DelayTaskEnvelope.getTraceId()}：次之沿用延遲任務外殼內已顯式設定之追蹤碼。</li>
 *   <li>{@link TraceConstants#generateTraceId()}：當上述上下文皆為空（如背景排程執行緒）時，自動產生 32 碼 UUID 兜底。</li>
 * </ol>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public final class RabbitTraceIdResolver {

    /**
     * 私有建構子：禁止外部實例化純靜態工具類
     */
    private RabbitTraceIdResolver() {
        throw new UnsupportedOperationException("RabbitTraceIdResolver 為純靜態工具類，禁止實例化");
    }

    /**
     * 依三層優先順序解析全鏈路追蹤碼，並於必要時同步回填至 {@link DelayTaskEnvelope}
     *
     * @param event 待發布之業務事件或 {@link DelayTaskEnvelope}（可為 {@code null}）
     * @return 保證非空且非空白之全鏈路追蹤碼
     */
    public static String resolve(BaseEvent event) {
        // 1. 最高優先：讀取當前執行緒 SLF4J MDC 上下文中的 traceId
        String mdcTraceId = MDC.get(TraceConstants.MDC_TRACE_ID_KEY);
        if (mdcTraceId != null && !mdcTraceId.isBlank()) {
            syncEnvelopeTraceIdIfMissing(event, mdcTraceId);
            return mdcTraceId;
        }

        // 2. 次高優先：若事件為 DelayTaskEnvelope 且已顯式攜帶 traceId，直接沿用
        if (event instanceof DelayTaskEnvelope<?> envelope
                && envelope.getTraceId() != null
                && !envelope.getTraceId().isBlank()) {
            return envelope.getTraceId();
        }

        // 3. 最終兜底：自動產生 32 碼無連字號 UUID，避免背景執行緒投遞導致 X-Trace-Id 遺失
        String generated = TraceConstants.generateTraceId();
        syncEnvelopeTraceIdIfMissing(event, generated);
        return generated;
    }

    /**
     * 當事件為 {@link DelayTaskEnvelope} 且原本未填入 {@code traceId} 時，將解析完成之追蹤碼回填至外殼，
     * 確保 AMQP Header 與 JSON 載荷內的追蹤碼完全一致
     *
     * @param event   待檢視之事件載荷
     * @param traceId 已解析之非空追蹤碼
     */
    private static void syncEnvelopeTraceIdIfMissing(BaseEvent event, String traceId) {
        if (event instanceof DelayTaskEnvelope<?> envelope
                && (envelope.getTraceId() == null || envelope.getTraceId().isBlank())) {
            envelope.setTraceId(traceId);
        }
    }
}
