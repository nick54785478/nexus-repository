package com.blcpgt.sdk.rabbitmq.application.contract;

import com.blcpgt.sdk.core.model.BaseEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * 通用延遲任務外殼 (用於 RabbitMQ 延遲調度，實作共用 {@link BaseEvent} 契約)
 * 100% 純 Java (JDK 21)
 */
public class DelayTaskEnvelope<T> implements BaseEvent {

    private static final long serialVersionUID = 1L;

    /**
     * 延遲任務唯一標識
     */
    private String taskId;

    /**
     * 任務類型 (如: OrderAutoCancel, CouponExpiration)
     */
    private String taskType;

    /**
     * 預期延遲毫秒數
     */
    private long delayMillis;

    /**
     * 全鏈路追蹤 ID
     */
    private String traceId;

    /**
     * 建立時間戳 (Epoch Millis)
     */
    private long timestamp;

    /**
     * 延遲任務載荷資料
     */
    private T payload;

    public DelayTaskEnvelope() {
        this.taskId = UUID.randomUUID().toString();
        this.timestamp = Instant.now().toEpochMilli();
    }

    public DelayTaskEnvelope(String taskId, String taskType, long delayMillis, String traceId, long timestamp, T payload) {
        this.taskId = taskId != null ? taskId : UUID.randomUUID().toString();
        this.taskType = taskType;
        this.delayMillis = delayMillis;
        this.traceId = traceId;
        this.timestamp = timestamp > 0 ? timestamp : Instant.now().toEpochMilli();
        this.payload = payload;
    }

    public static <T> DelayTaskEnvelope<T> of(String taskType, T payload, long delayMillis, String traceId) {
        return new DelayTaskEnvelope<>(
                UUID.randomUUID().toString(),
                taskType,
                delayMillis,
                traceId,
                Instant.now().toEpochMilli(),
                payload
        );
    }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public String getTaskType() {
        return taskType;
    }

    public void setTaskType(String taskType) {
        this.taskType = taskType;
    }

    public long getDelayMillis() {
        return delayMillis;
    }

    public void setDelayMillis(long delayMillis) {
        this.delayMillis = delayMillis;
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

    public T getPayload() {
        return payload;
    }

    public void setPayload(T payload) {
        this.payload = payload;
    }
}
