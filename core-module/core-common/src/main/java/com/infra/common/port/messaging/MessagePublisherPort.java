package com.infra.common.port.messaging;

import java.util.Collection;

/**
 * 通用訊息發布 Port 契約 (無關領域模型，用於底層通知、日誌同步、跨系統廣播)
 * 區分於專注於 DDD 狀態變更外殼的 DomainEventPublisherPort
 */
public interface MessagePublisherPort {

    /**
     * 發布單筆任意載荷至指定主題 (不指定分區鍵)
     *
     * @param topic   訊息目標主題
     * @param payload 訊息主體載荷
     */
    void publish(String topic, Object payload);

    /**
     * 發布單筆任意載荷至指定主題並指定分區鍵值 (保證同 Key 循序性)
     *
     * @param topic   訊息目標主題
     * @param key     分區鍵值 (Partition Key)
     * @param payload 訊息主體載荷
     */
    void publish(String topic, String key, Object payload);

    /**
     * 批次發布多個常規載荷至指定主題 (多任務發布，不指定分區鍵)
     *
     * @param topic    訊息目標主題
     * @param payloads 訊息載荷集合
     */
    void publishAll(String topic, Collection<?> payloads);

    /**
     * 批次發布多個常規載荷至指定主題並指定統一分區鍵值 (多任務發布)
     *
     * @param topic    訊息目標主題
     * @param key      統一分區鍵值
     * @param payloads 訊息載荷集合
     */
    void publishAll(String topic, String key, Collection<?> payloads);
}
