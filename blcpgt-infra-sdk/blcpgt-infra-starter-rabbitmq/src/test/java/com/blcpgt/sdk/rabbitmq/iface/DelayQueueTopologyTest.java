package com.blcpgt.sdk.rabbitmq.iface;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link DelayQueueTopology} 單元測試
 *
 * @author blcpgt
 * @since 1.0.0
 */
@DisplayName("DelayQueueTopology 延遲佇列拓撲建構工具測試")
class DelayQueueTopologyTest {

    /**
     * Feature: 預設 Direct Exchange 延遲佇列對建構
     * Scenario: 呼叫 DelayQueueTopology.ttlPair(ttlQueue, workQueue) 建立完整 TTL + DLX 佇列對
     * Given 指定 ttlQueue="order.delay.ttl.queue" 與 workQueue="order.delay.queue"
     * When 呼叫 DelayQueueTopology.ttlPair()
     * Then 應產出 2 個持久化 Queue，且緩衝佇列 x-dead-letter-exchange=""、x-dead-letter-routing-key="order.delay.queue"
     */
    @Test
    @DisplayName("Feature: DelayQueueTopology - Scenario: 一行建立預設 Direct Exchange TTL+DLX 佇列對")
    void shouldBuildDefaultDirectExchangeTtlPair() {
        Declarables declarables = DelayQueueTopology.ttlPair("order.delay.ttl.queue", "order.delay.queue");
        List<Queue> queues = declarables.getDeclarablesByType(Queue.class);

        assertThat(queues).hasSize(2);
        Queue ttlQueue = queues.stream().filter(q -> q.getName().equals("order.delay.ttl.queue")).findFirst().orElseThrow();
        Queue workQueue = queues.stream().filter(q -> q.getName().equals("order.delay.queue")).findFirst().orElseThrow();

        assertThat(ttlQueue.isDurable()).isTrue();
        assertThat(ttlQueue.getArguments())
                .containsEntry("x-dead-letter-exchange", "")
                .containsEntry("x-dead-letter-routing-key", "order.delay.queue");
        assertThat(workQueue.isDurable()).isTrue();
    }

    /**
     * Feature: 自訂 DLX 交換機之完整延遲拓撲建構與參數檢核
     * Scenario: 指定自訂 DLX 與 RoutingKey 時同步建構 DirectExchange、Binding 與雙佇列，並拒絕空白參數
     * Given 指定 dlx="order.dlx" 與 routingKey="order.expired"
     * When 呼叫四參數 ttlPair()
     * Then 應產出 1 個 DirectExchange、1 個 Binding 與 2 個 Queue；傳入空白名稱時應拋出 IllegalArgumentException
     */
    @Test
    @DisplayName("Feature: DelayQueueTopology - Scenario: 建立自訂 DLX 完整拓撲並驗證參數防護")
    void shouldBuildCustomDlxTopologyAndValidateArguments() {
        Declarables declarables = DelayQueueTopology.ttlPair(
                "order.ttl.q", "order.work.q", "order.dlx", "order.expired"
        );

        assertThat(declarables.getDeclarablesByType(DirectExchange.class))
                .singleElement()
                .extracting(DirectExchange::getName)
                .isEqualTo("order.dlx");
        assertThat(declarables.getDeclarablesByType(Binding.class))
                .singleElement()
                .extracting(Binding::getRoutingKey)
                .isEqualTo("order.expired");
        assertThat(declarables.getDeclarablesByType(Queue.class)).hasSize(2);

        assertThrows(IllegalArgumentException.class, () -> DelayQueueTopology.ttlPair("   ", "work.q"));
        assertThrows(NullPointerException.class, () -> DelayQueueTopology.ttlPair("ttl.q", null));
    }
}
