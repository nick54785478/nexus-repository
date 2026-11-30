package com.infra.common.model;

import java.io.Serializable;
import java.time.Instant;

/**
 * 領域事件最高契約介面
 * 任何領域事件皆須具備事件 ID、目標聚合 ID (自動映射為 Kafka Partition Key) 與發生時間
 */
public interface DomainEvent extends Serializable {

    /**
     * 取得領域事件唯一識別碼 (用於消費端冪等防重)
     */
    String getEventId();

    /**
     * 取得目標聚合根識別碼 (如 orderId, userId，自動做為 Kafka Partition Key 保障循序性)
     */
    String getTargetId();

    /**
     * 取得領域事件實際發生時間戳
     */
    Instant getOccurredAt();
}
