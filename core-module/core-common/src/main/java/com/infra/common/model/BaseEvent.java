package com.infra.common.model;

import java.time.Instant;
import java.util.UUID;

/**
 * 領域事件通用抽象基類 (100% 純 Java 21)
 * 提供預設自動生成 eventId 與 occurredAt，下游微服務實體事件可直接繼承
 */
public abstract class BaseEvent implements DomainEvent {

    private static final long serialVersionUID = 1L;

    private final String eventId;
    private final String targetId;
    private final Instant occurredAt;

    /**
     * 建構子：自動生成 UUID eventId 與當前發生時間戳
     *
     * @param targetId 目標聚合識別碼 (如訂單編號、帳號 ID)，將作為 Kafka 分區鍵
     */
    protected BaseEvent(String targetId) {
        this(UUID.randomUUID().toString(), targetId, Instant.now());
    }

    /**
     * 完整全參建構子 (供自訂或反序列化使用)
     */
    protected BaseEvent(String eventId, String targetId, Instant occurredAt) {
        this.eventId = eventId != null ? eventId : UUID.randomUUID().toString();
        this.targetId = targetId;
        this.occurredAt = occurredAt != null ? occurredAt : Instant.now();
    }

    @Override
    public String getEventId() {
        return eventId;
    }

    @Override
    public String getTargetId() {
        return targetId;
    }

    @Override
    public Instant getOccurredAt() {
        return occurredAt;
    }
}
