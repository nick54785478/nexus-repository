package com.infra.common.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * 通用領域事件外殼 (用於 Kafka 等流式發布)
 * 100% 純 Java (JDK 21)
 */
public class EventEnvelope<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 事件唯一標識 ID */
    private String eventId;

    /** 事件類型 (如: OrderCreated, UserRegistered) */
    private String eventType;

    /** 全鏈路追蹤 ID */
    private String traceId;

    /** 事件產生時間戳 (Epoch Millis) */
    private long timestamp;

    /** 領域事件本體資料 */
    private T data;

    public EventEnvelope() {
        this.eventId = UUID.randomUUID().toString();
        this.timestamp = Instant.now().toEpochMilli();
    }

    public EventEnvelope(String eventId, String eventType, String traceId, long timestamp, T data) {
        this.eventId = eventId != null ? eventId : UUID.randomUUID().toString();
        this.eventType = eventType;
        this.traceId = traceId;
        this.timestamp = timestamp > 0 ? timestamp : Instant.now().toEpochMilli();
        this.data = data;
    }

    public static <T> EventEnvelope<T> of(String eventType, T data, String traceId) {
        return new EventEnvelope<>(
                UUID.randomUUID().toString(),
                eventType,
                traceId,
                Instant.now().toEpochMilli(),
                data
        );
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}
