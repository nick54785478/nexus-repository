package com.infra.kafka.adapter;

import com.infra.common.model.DomainEvent;
import com.infra.common.port.messaging.DomainEventPublisherPort;
import com.infra.kafka.template.InfraKafkaTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Collection;

/**
 * 領域事件發布器 Kafka 適配器實作類別 (Domain Event Publisher Kafka Adapter)
 * <p>
 * <b>【架構定位】</b><br>
 * 本類別為六角架構（Ports and Adapters）中的 Secondary Adapter（輸出適配器），
 * 實作定義於 {@code core-common} 契約層之 {@link DomainEventPublisherPort} 介面。
 * 專門負責處理領域模型產生的 {@link DomainEvent} 事件對象，並將其橋接至底層 Kafka 基礎設施。
 * </p>
 * <p>
 * <b>【分區順序性保證 (Partition Ordering)】</b><br>
 * 本適配器在呼叫底層發送時，會強制提取 {@link DomainEvent#getTargetId()}（例如訂單號、使用者 ID）
 * 作為 Kafka 的分區鍵（Partition Key）。依據 Kafka 的雜湊演算法，同一個目標聚合根的所有後續事件
 * 將被穩定路由至同一 Partition，從架構層面根本杜絕微服務非同步事件亂序消費引發的業務異常。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 * @see com.infra.common.port.messaging.DomainEventPublisherPort
 * @see com.infra.common.model.DomainEvent
 * @see com.infra.kafka.template.InfraKafkaTemplate
 */
@Slf4j
@RequiredArgsConstructor
public class KafkaDomainEventPublisherAdapter implements DomainEventPublisherPort {

    /**
     * 底層增強型 Kafka 執行模板
     */
    private final InfraKafkaTemplate infraKafkaTemplate;

    /**
     * 單筆發布領域事件至指定 Kafka 主題
     *
     * @param topic 目標 Kafka Topic 名稱
     * @param event 領域事件物件實例（必須實作 {@link DomainEvent} 或繼承 {@link com.infra.common.model.BaseEvent}）
     * @param <E>   領域事件型別約束
     */
    @Override
    public <E extends DomainEvent> void publish(String topic, E event) {
        String partitionKey = event.getTargetId();
        log.debug("[DomainEvent-Publisher] 發布單筆領域事件至 Topic: [{}], EventId: [{}], TargetId(PartitionKey): [{}]",
                topic, event.getEventId(), partitionKey);
        infraKafkaTemplate.send(topic, partitionKey, event);
    }

    /**
     * 批次多任務發布領域事件列表至指定 Kafka 主題
     *
     * @param topic  目標 Kafka Topic 名稱
     * @param events 領域事件集合
     * @param <E>    領域事件型別約束
     */
    @Override
    public <E extends DomainEvent> void publishAll(String topic, Collection<E> events) {
        if (events == null || events.isEmpty()) {
            return;
        }
        log.debug("[DomainEvent-Publisher] 批次發布 [{}] 筆領域事件至 Topic: [{}]", events.size(), topic);
        for (E event : events) {
            publish(topic, event);
        }
    }
}
