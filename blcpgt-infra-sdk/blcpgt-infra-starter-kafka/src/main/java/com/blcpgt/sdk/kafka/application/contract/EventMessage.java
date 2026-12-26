package com.blcpgt.sdk.kafka.application.contract;

import com.blcpgt.sdk.core.model.BaseEvent;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 通用事件聚合封裝 Record (Event Envelope / Message — 不可變純資料載體)
 * <p>
 * <b>【架構定位】</b><br>
 * 命名保持技術無關（不帶有 Kafka 等底層 MQ 字眼），便於未來多 MQ 擴充時無痛抽離至 {@code blcpgt-infra-core} 共用。<br>
 * 採用 Java 21 {@code record} 保證事件封裝天然不可變（Immutable），由發布端自動生成並聚合中繼資料後，
 * 透過 Jackson 3 序列化為標準 JSON 字串投遞至下游 {@link com.blcpgt.sdk.kafka.iface.BaseEventHandler}。
 * </p>
 *
 * @param eventId    自動生成之全域唯一事件識別碼 (UUID)，供消費端冪等防重
 * @param eventType  業務事件類別名稱 ({@code payload.getClass().getSimpleName()})
 * @param targetId   目標實體識別碼（同步作為分區／路由鍵保序，可為 {@code null}）
 * @param occurredAt 事件發生／生成時間戳 ({@link Instant})
 * @param traceId    自 {@code MDC} 自動擷取之全鏈路追蹤碼（可為 {@code null}）
 * @param payload    實作 {@link BaseEvent} 的純業務事件載荷
 * @param <E>        業務事件型別
 * @author blcpgt
 * @since 1.0.0
 */
public record EventMessage<E extends BaseEvent>(
        String eventId,
        String eventType,
        String targetId,
        Instant occurredAt,
        String traceId,
        E payload
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 靜態工廠方法：自動生成 {@code eventId}、{@code eventType} 與 {@code occurredAt}，並聚合純業務事件載荷
     *
     * @param targetId 目標實體識別碼（可為 {@code null}）
     * @param traceId  全鏈路追蹤識別碼（可為 {@code null}）
     * @param payload  實作 {@link BaseEvent} 的純業務事件載荷，不可為 {@code null}
     * @param <E>      業務事件型別
     * @return 不可變之 {@link EventMessage} 實例
     */
    public static <E extends BaseEvent> EventMessage<E> of(String targetId, String traceId, E payload) {
        Objects.requireNonNull(payload, "事件載荷 (BaseEvent) 不得為 null");
        return new EventMessage<>(
                UUID.randomUUID().toString(),
                payload.getClass().getSimpleName(),
                targetId,
                Instant.now(),
                traceId,
                payload
        );
    }
}
