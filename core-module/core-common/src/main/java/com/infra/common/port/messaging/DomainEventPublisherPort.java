package com.infra.common.port.messaging;

import com.infra.common.model.DomainEvent;

import java.util.Collection;

/**
 * 領域事件專用發布 Port 契約 (DDD 語意、高吞吐、聚合分區循序保證)
 * 強制要求傳入 DomainEvent，並自動將 targetId 映射為底層 Kafka Partition Key
 */
public interface DomainEventPublisherPort {

    /**
     * 單筆發布領域事件至指定主題
     *
     * @param topic 目標主題
     * @param event 領域事件實例 (實作 DomainEvent 或繼承 BaseEvent)
     * @param <E>   領域事件型別
     */
    <E extends DomainEvent> void publish(String topic, E event);

    /**
     * 批次發布多個領域事件至指定主題 (多任務批次發布)
     *
     * @param topic  目標主題
     * @param events 領域事件集合
     * @param <E>    領域事件型別
     */
    <E extends DomainEvent> void publishAll(String topic, Collection<E> events);
}
