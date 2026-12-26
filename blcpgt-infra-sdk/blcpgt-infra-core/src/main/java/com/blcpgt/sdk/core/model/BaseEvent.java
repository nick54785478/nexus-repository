package com.blcpgt.sdk.core.model;

import java.io.Serializable;

/**
 * 跨訊息佇列通用基礎事件標記契約介面 (100% 純 Java 21)
 * <p>
 * <b>【架構定位】</b><br>
 * 位於 {@code blcpgt-infra-core} 共用核心基座（零 Spring、零 JPA、零 Lombok），
 * 作為跨 MQ 切片（如 Kafka {@code KafkaMessagePublisher}、RabbitMQ {@code RabbitDelayPublisher}）
 * 統一的純粹業務事件載荷標記契約，支援一般類別或 Java 21 {@code record} 直接實作。<br>
 * 技術性事件中繼資料（如 {@code eventId}、{@code eventType}、{@code targetId}、{@code occurredAt}、{@code traceId}）
 * 不由業務事件重複宣告，統一交由各訊息發布端自動生成並聚合封裝。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface BaseEvent extends Serializable {
}
