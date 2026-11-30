package com.infra.common.port.messaging;

import com.infra.common.model.DelayTaskEnvelope;

/**
 * 延遲佇列發布 Port 契約 (時間調度、TTL/DLX 延遲死信語意)
 * 預設適配器實現為 RabbitMQ
 */
public interface DelayQueuePublisherPort {

    /**
     * 發布具有指定延遲時間的訊息
     *
     * @param queueOrRoutingKey 目標佇列或路由鍵
     * @param message           任務主體
     * @param delayMillis       延遲毫秒數
     */
    void publishDelayed(String queueOrRoutingKey, Object message, long delayMillis);

    /**
     * 發布統一延遲任務外殼
     *
     * @param queueOrRoutingKey 目標佇列或路由鍵
     * @param taskEnvelope      延遲任務外殼
     * @param <T>               承載資料型態
     */
    <T> void publishDelayed(String queueOrRoutingKey, DelayTaskEnvelope<T> taskEnvelope);
}
