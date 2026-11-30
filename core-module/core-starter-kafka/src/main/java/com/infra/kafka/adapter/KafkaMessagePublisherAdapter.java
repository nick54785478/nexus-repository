package com.infra.kafka.adapter;

import com.infra.common.port.messaging.MessagePublisherPort;
import com.infra.kafka.template.InfraKafkaTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Collection;

/**
 * 通用常規訊息發布器 Kafka 適配器實作類別 (General Message Publisher Kafka Adapter)
 * <p>
 * <b>【架構定位】</b><br>
 * 本類別為六角架構中的 Secondary Adapter（輸出適配器），
 * 實作定義於 {@code core-common} 契約層之 {@link MessagePublisherPort} 介面。
 * 專門負責處理非 DDD 領域事件之常規資料、廣播通知、日誌串流與跨系統數據同步等。
 * </p>
 * <p>
 * <b>【開放性與靈活性】</b><br>
 * 本適配器接受任意 {@link Object} 型態之載荷，不強迫業務物件繼承特定基類；
 * 支援單筆或多任務批次發布，與專注於領域聚合約束的
 * {@link KafkaDomainEventPublisherAdapter} 形成明確的關注點分離與職責邊界。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 * @see com.infra.common.port.messaging.MessagePublisherPort
 * @see com.infra.kafka.template.InfraKafkaTemplate
 */
@Slf4j
@RequiredArgsConstructor
public class KafkaMessagePublisherAdapter implements MessagePublisherPort {

    /**
     * 底層增強型 Kafka 執行模板
     */
    private final InfraKafkaTemplate infraKafkaTemplate;

    /**
     * 單筆發布常規訊息至指定主題 (不指定分區鍵)
     *
     * @param topic   目標 Kafka Topic 名稱
     * @param payload 訊息載荷（任意 Serializable 或由 Serializer 支援之 Java 物件）
     */
    @Override
    public void publish(String topic, Object payload) {
        log.debug("[Message-Publisher] 發布無 Key 單筆訊息至 Topic: [{}]", topic);
        infraKafkaTemplate.send(topic, null, payload);
    }

    /**
     * 單筆發布常規訊息至指定主題並指定分區鍵
     *
     * @param topic   目標 Kafka Topic 名稱
     * @param key     分區鍵值（Partition Key）
     * @param payload 訊息載荷
     */
    @Override
    public void publish(String topic, String key, Object payload) {
        log.debug("[Message-Publisher] 發布帶 Key 單筆訊息至 Topic: [{}], Key: [{}]", topic, key);
        infraKafkaTemplate.send(topic, key, payload);
    }

    /**
     * 多任務批次發布常規訊息列表至指定主題 (不指定分區鍵)
     *
     * @param topic    目標 Kafka Topic 名稱
     * @param payloads 訊息載荷集合
     */
    @Override
    public void publishAll(String topic, Collection<?> payloads) {
        if (payloads == null || payloads.isEmpty()) {
            return;
        }
        log.debug("[Message-Publisher] 批次發布 [{}] 筆無 Key 訊息至 Topic: [{}]", payloads.size(), topic);
        for (Object payload : payloads) {
            publish(topic, payload);
        }
    }

    /**
     * 多任務批次發布常規訊息列表至指定主題並指定統一分區鍵
     *
     * @param topic    目標 Kafka Topic 名稱
     * @param key      統一分區鍵值（Partition Key）
     * @param payloads 訊息載荷集合
     */
    @Override
    public void publishAll(String topic, String key, Collection<?> payloads) {
        if (payloads == null || payloads.isEmpty()) {
            return;
        }
        log.debug("[Message-Publisher] 批次發布 [{}] 筆帶 Key 訊息至 Topic: [{}], Key: [{}]", payloads.size(), topic, key);
        for (Object payload : payloads) {
            publish(topic, key, payload);
        }
    }
}
