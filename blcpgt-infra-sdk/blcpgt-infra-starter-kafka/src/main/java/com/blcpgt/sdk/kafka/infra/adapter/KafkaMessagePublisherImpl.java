package com.blcpgt.sdk.kafka.infra.adapter;

import com.blcpgt.sdk.kafka.application.port.KafkaMessagePublisher;
import com.blcpgt.sdk.kafka.config.KafkaSdkProperties;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.kafka.application.contract.EventMessage;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * {@link KafkaMessagePublisher} 預設實作類別 (SDK Implementation)
 * <p>
 * <b>【架構定位】</b><br>
 * 直接封裝 Spring 官方 {@link KafkaTemplate} 與 Jackson 3 {@link ObjectMapper}，內聚以下核心能力：
 * <ul>
 *   <li><b>事件中繼資料自動生成與聚合</b>：發布時自動產生 {@code eventId}、{@code eventType}、{@code occurredAt}
 *       與 {@code traceId}，結合 {@code targetId} 與純業務事件 {@link BaseEvent} 聚合為 {@link EventMessage}。</li>
 *   <li><b>Jackson JSON 序列化</b>：將聚合完成的 {@link EventMessage} 明確轉換為標準 JSON 字串後發布，
 *       避免跨微服務類別耦合，供消費端 EventHandler (Consumer) 直接解析消費。</li>
 *   <li><b>標準 Header 透傳</b>：自動寫入 {@value KafkaMessagePublisher#EVENT_ID_HEADER}、
 *       {@value KafkaMessagePublisher#EVENT_TYPE_HEADER}，並於 {@code blcpgt.kafka.trace-enabled=true} 且
 *       {@link MDC} 存在 {@code traceId} 時寫入 {@value KafkaMessagePublisher#TRACE_HEADER}。</li>
 *   <li><b>非同步回呼觀測日誌</b>：透過 {@link CompletableFuture#whenComplete} 記錄 Partition、Offset、EventId 與 EventType。</li>
 * </ul>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public class KafkaMessagePublisherImpl implements KafkaMessagePublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaMessagePublisherImpl.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final KafkaSdkProperties properties;
    private final ObjectMapper objectMapper;

    /**
     * 建構子：注入 Spring 原生 {@link KafkaTemplate}、SDK 配置屬性與 Jackson {@link ObjectMapper}
     *
     * @param kafkaTemplate Spring Boot 自動配置的原生 KafkaTemplate
     * @param properties    Kafka SDK 外部化配置屬性
     * @param objectMapper  Jackson 3 ObjectMapper（負責將聚合後的事件封裝轉換為 JSON 字串）
     */
    @SuppressWarnings("unchecked")
    public KafkaMessagePublisherImpl(KafkaTemplate<?, ?> kafkaTemplate,
                                     KafkaSdkProperties properties,
                                     ObjectMapper objectMapper) {
        this.kafkaTemplate = (KafkaTemplate<String, Object>) Objects.requireNonNull(kafkaTemplate, "kafkaTemplate 不得為 null");
        this.properties = Objects.requireNonNull(properties, "properties 不得為 null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper 不得為 null");
    }

    /**
     * 單筆非同步發布 {@link BaseEvent} 至指定 Kafka Topic
     * <ol>
     *   <li>擷取 MDC {@code traceId}（若啟用追蹤）。</li>
     *   <li>自動生成 {@code eventId}、{@code eventType}、{@code occurredAt}，聚合為 {@link EventMessage}。</li>
     *   <li>透過 Jackson {@link ObjectMapper} 將聚合事件序列化為 JSON 字串。</li>
     *   <li>附帶標準 Record Headers 並透過 {@link KafkaTemplate} 非同步投遞至目標 Topic。</li>
     * </ol>
     *
     * @param topic    目標主題名稱
     * @param targetId 目標實體識別碼（同步作為 Partition Key，可為 {@code null}）
     * @param event    純業務事件主體載荷，不可為 {@code null}
     * @param <E>      事件型別
     */
    @Override
    public <E extends BaseEvent> void publish(String topic, String targetId, E event) {
        // 1. 前置參數檢核，確保目標主題與業務事件載荷非空
        Objects.requireNonNull(topic, "目標主題名稱 (topic) 不得為 null");
        Objects.requireNonNull(event, "事件載荷 (BaseEvent) 不得為 null");

        // 2. 擷取 MDC 追蹤碼、自動生成並聚合事件中繼資料 (eventId / eventType / occurredAt)，再透過 Jackson 序列化為 JSON 字串
        String traceId = resolveTraceId();
        EventMessage<E> envelope = EventMessage.of(targetId, traceId, event);
        String jsonPayload = serializeToJson(topic, envelope);

        // 3. 建立 ProducerRecord (以 targetId 作為 Partition Key 確保同實體分區保序)，並寫入標準觀測與鏈路追蹤 Headers
        ProducerRecord<String, Object> producerRecord = new ProducerRecord<>(topic, targetId, jsonPayload);
        producerRecord.headers().add(new RecordHeader(EVENT_ID_HEADER, envelope.eventId().getBytes(StandardCharsets.UTF_8)));
        producerRecord.headers().add(new RecordHeader(EVENT_TYPE_HEADER, envelope.eventType().getBytes(StandardCharsets.UTF_8)));
        if (traceId != null) {
            producerRecord.headers().add(new RecordHeader(TRACE_HEADER, traceId.getBytes(StandardCharsets.UTF_8)));
        }

        log.debug("[Kafka-SDK] 準備非同步投遞 JSON 事件至 Topic: [{}], TargetId(Key): [{}], EventId: [{}], EventType: [{}], TraceId: [{}]",
                topic, targetId, envelope.eventId(), envelope.eventType(), traceId);

        // 4. 非同步發送至 Kafka 並掛載結果回呼：失敗記錄完整錯誤堆疊，成功輸出 Partition 與 Offset 供觀測排查
        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(producerRecord);
        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("[Kafka-SDK] 事件發送失敗！Topic: [{}], TargetId: [{}], EventId: [{}], EventType: [{}], 原因: {}",
                        topic, targetId, envelope.eventId(), envelope.eventType(), ex.getMessage(), ex);
            } else if (result != null && result.getRecordMetadata() != null) {
                log.debug("[Kafka-SDK] 事件發送成功！Topic: [{}], EventId: [{}], EventType: [{}], Partition: [{}], Offset: [{}]",
                        topic,
                        envelope.eventId(),
                        envelope.eventType(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }

    /**
     * 批次發布多筆事件至指定 Topic（指定統一 Partition Key）並附帶批次摘要日誌
     *
     * @param topic    目標主題名稱
     * @param targetId 統一目標識別碼（Partition Key，可為 {@code null}）
     * @param events   事件集合
     * @param <E>      事件型別
     */
    @Override
    public <E extends BaseEvent> void publishAll(String topic, String targetId, Collection<E> events) {
        if (events == null || events.isEmpty()) {
            return;
        }
        log.debug("[Kafka-SDK] 批次發布 [{}] 筆事件至 Topic: [{}], TargetId(Key): [{}]", events.size(), topic, targetId);
        for (E event : events) {
            publish(topic, targetId, event);
        }
    }

    /**
     * 批次發布多筆事件至指定 Topic（不指定分區鍵）並附帶批次摘要日誌
     *
     * @param topic  目標主題名稱
     * @param events 事件集合
     * @param <E>    事件型別
     */
    @Override
    public <E extends BaseEvent> void publishAll(String topic, Collection<E> events) {
        if (events == null || events.isEmpty()) {
            return;
        }
        log.debug("[Kafka-SDK] 批次發布 [{}] 筆事件至 Topic: [{}] (無分區鍵負載均衡)", events.size(), topic);
        for (E event : events) {
            publish(topic, event);
        }
    }

    /**
     * 自當前執行緒之 {@link MDC} 解析全鏈路追蹤識別碼 ({@code traceId})
     * <p>
     * 當 {@code blcpgt.kafka.trace-enabled=false} 或 MDC 未設定有效非空白 {@code traceId} 時回傳 {@code null}，
     * 確保不對 Kafka 封裝與 Record Header 寫入無效追蹤資訊。
     * </p>
     *
     * @return 有效的全鏈路追蹤識別碼；停用追蹤或不存在時回傳 {@code null}
     */
    private String resolveTraceId() {
        // 若外部配置關閉全鏈路追蹤，直接略過 MDC 讀取
        if (!properties.isTraceEnabled()) {
            return null;
        }
        String traceId = MDC.get("traceId");
        return (traceId != null && !traceId.isBlank()) ? traceId : null;
    }

    /**
     * 透過 Jackson 3 {@link ObjectMapper} 將聚合完成的標準事件封裝序列化為 JSON 字串
     * <p>
     * 統一於生產端完成 JSON 轉換以消除跨微服務類別耦合；若序列化過程發生 {@link JacksonException}，
     * 將立即記錄詳細錯誤日誌（含 Topic、EventId、EventType）並拋出 {@link IllegalStateException} 快速失敗，
     * 避免靜默吞錯導致下游漏消費。
     * </p>
     *
     * @param topic    目標主題名稱（供異常日誌定位）
     * @param envelope 已聚合中繼資料與業務載荷之標準事件封裝
     * @param <E>      實作 {@link BaseEvent} 的業務事件型別
     * @return 序列化完成之標準 JSON 字串
     * @throws IllegalStateException 當 Jackson 無法將事件封裝序列化為 JSON 時拋出
     */
    private <E extends BaseEvent> String serializeToJson(String topic, EventMessage<E> envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JacksonException ex) {
            // 記錄完整事件定位資訊後快速失敗，避免異常載荷靜默遺失
            log.error("[Kafka-SDK] 事件 JSON 序列化失敗！Topic: [{}], EventId: [{}], EventType: [{}], 原因: {}",
                    topic, envelope.eventId(), envelope.eventType(), ex.getMessage(), ex);
            throw new IllegalStateException(
                    "Kafka 事件 JSON 序列化失敗 (eventId=" + envelope.eventId() + ", eventType=" + envelope.eventType() + ")",
                    ex
            );
        }
    }
}
