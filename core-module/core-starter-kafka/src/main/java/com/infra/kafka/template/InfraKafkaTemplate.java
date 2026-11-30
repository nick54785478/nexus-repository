package com.infra.kafka.template;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.slf4j.MDC;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

/**
 * 企業級增強型 Kafka 訊息發送底層模板 (Enhanced Kafka Execution Template)
 * <p>
 * <b>【架構定位】</b><br>
 * 本類別屬於 {@code core-starter-kafka} 的核心基礎設施模板，位於 Port-Adapter 架構的最底層。
 * 它統一封裝了 Spring 原生 {@link KafkaTemplate} 的異步調用細節，作為
 * {@link com.infra.kafka.adapter.KafkaDomainEventPublisherAdapter} 與
 * {@link com.infra.kafka.adapter.KafkaMessagePublisherAdapter} 共同委託的底層發送引擎。
 * </p>
 * <p>
 * <b>【核心特性】</b>
 * <ul>
 *   <li><b>全鏈路追蹤自動透傳 (Distributed Tracing)：</b>自動從日誌上下文 {@link MDC} 中提取 {@code traceId}，
 *       並轉換為 UTF-8 位元組寫入 Kafka 標頭 {@code X-Trace-Id}，確保跨微服務異步事件的可觀測性。</li>
 *   <li><b>非同步回呼與可觀測性 (Async Callback Logging)：</b>基於 {@link CompletableFuture} 註冊非同步回呼，
 *       發送成功時記錄目標 Partition 與 Offset，發送失敗時輸出詳細錯誤堆疊，便於問題排查。</li>
 *   <li><b>非阻塞高吞吐：</b>底層完全非同步，回傳 Future 句柄，呼叫方可視需要選擇非同步監聽或阻塞等待結果。</li>
 * </ul>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 * @see org.springframework.kafka.core.KafkaTemplate
 * @see org.apache.kafka.clients.producer.ProducerRecord
 */
@Slf4j
public class InfraKafkaTemplate {

    /**
     * 全鏈路追蹤識別碼於 Kafka 訊息標頭（Record Header）之標準鍵名
     */
    public static final String TRACE_HEADER = "X-Trace-Id";

    /**
     * Spring 官方提供的原生 Kafka 操作模板
     */
    private final KafkaTemplate<String, Object> kafkaTemplate;

    /**
     * 建構子：注入 Spring Boot 官方提供的原生 Kafka 操作模板
     *
     * @param kafkaTemplate 官方 KafkaTemplate 實例 (支援泛型萬用字元相容)
     */
    @SuppressWarnings("unchecked")
    public InfraKafkaTemplate(KafkaTemplate<?, ?> kafkaTemplate) {
        this.kafkaTemplate = (KafkaTemplate<String, Object>) kafkaTemplate;
    }

    /**
     * 非同步發送 Kafka 訊息至指定主題 (支援自訂分區鍵與 TraceId 自動注入)
     * <p>
     * <b>處理流程：</b>
     * <ol>
     *   <li>組裝原生 {@link ProducerRecord} 物件。</li>
     *   <li>嘗試從當前執行緒之 {@link MDC} 讀取 {@code traceId}，若存在則寫入 {@code X-Trace-Id} 標頭。</li>
     *   <li>調用 {@link KafkaTemplate#send(ProducerRecord)} 啟動非同步發送。</li>
     *   <li>透過 {@link CompletableFuture#whenComplete} 註冊回呼日誌，即時監控投遞狀態。</li>
     * </ol>
     * </p>
     *
     * @param topic   目標主題名稱（Topic Name），不可為空
     * @param key     分區鍵值（Partition Key），用於 Kafka 雜湊決定分區以確保順序性；若為 null 則由 Kafka 預設分區器負載均衡
     * @param payload 訊息本體載荷（Payload），將透過 Spring Kafka 配置之 Serializer（通常為 JSON 或 String）序列化
     * @return 包含發送結果與中繼資料（Topic, Partition, Offset）的 {@link CompletableFuture} 非同步憑證
     */
    public CompletableFuture<SendResult<String, Object>> send(String topic, String key, Object payload) {
        // 1. 建立 Kafka 生產者記錄
        ProducerRecord<String, Object> record = new ProducerRecord<>(topic, key, payload);

        // 2. 注入全鏈路追蹤 ID 至 Kafka Header (技術基礎設施職責，與業務領域模型完全解耦)
        String traceId = MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            record.headers().add(new RecordHeader(TRACE_HEADER, traceId.getBytes(StandardCharsets.UTF_8)));
        }

        log.debug("[Kafka-Producer] 準備非同步投遞訊息至 Topic: [{}], Key: [{}], TraceId: [{}]", topic, key, traceId);

        // 3. 委託底層 KafkaTemplate 進行非同步網路投遞
        CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(record);

        // 4. 掛載非同步回呼日誌監控 (不阻塞呼叫方執行緒)
        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("[Kafka-Producer] ❌ 訊息發送失敗！Topic: [{}], Key: [{}], 原因: {}",
                        topic, key, ex.getMessage(), ex);
            } else {
                log.debug("[Kafka-Producer] ✅ 訊息發送成功！Topic: [{}], Partition: [{}], Offset: [{}]",
                        topic,
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });

        return future;
    }
}
