package com.infra.rabbitmq.application.contract;

import com.blcpgt.sdk.core.model.BaseEvent;

import java.io.Serial;

/**
 * RabbitMQ 延遲範例觸發事件 (Delay Sample Triggered Event)
 * <p>
 * <b>【架構定位與命名規範】</b><br>
 * 遵循 AGENTS.md 規範：{@code N + Ved + Event}；統一收斂於 {@code application/contract/} 套件，
 * 實作共用核心契約 {@link BaseEvent}，維持 100% 純 Java（零 Lombok、零 Spring、零 Jackson 註解）。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
public class DelaySampleTriggeredEvent implements BaseEvent {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String bizId;
    private final String content;
    private final long delaySeconds;
    private final long sentAt;

    /**
     * 建立延遲範例觸發事件
     *
     * @param bizId        業務單號或追蹤標識
     * @param content      測試訊息內容
     * @param delaySeconds 延遲秒數
     * @param sentAt       發送當下之毫秒時間戳
     */
    public DelaySampleTriggeredEvent(String bizId, String content, long delaySeconds, long sentAt) {
        this.bizId = bizId;
        this.content = content;
        this.delaySeconds = delaySeconds;
        this.sentAt = sentAt;
    }

    public String getBizId() {
        return bizId;
    }

    public String getContent() {
        return content;
    }

    public long getDelaySeconds() {
        return delaySeconds;
    }

    public long getSentAt() {
        return sentAt;
    }

    @Override
    public String toString() {
        return "DelaySampleTriggeredEvent{" +
                "bizId='" + bizId + '\'' +
                ", content='" + content + '\'' +
                ", delaySeconds=" + delaySeconds +
                ", sentAt=" + sentAt +
                '}';
    }
}
