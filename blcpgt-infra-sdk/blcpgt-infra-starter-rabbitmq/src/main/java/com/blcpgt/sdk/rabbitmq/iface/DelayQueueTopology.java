package com.blcpgt.sdk.rabbitmq.iface;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;

import java.util.Objects;

/**
 * RabbitMQ 延遲佇列拓撲輕量建構工具 (TTL + DLX Declarables Factory)
 * <p>
 * <b>【架構定位】</b><br>
 * 消除下游微服務每建立一組 TTL + DLX 延遲佇列就必須重複撰寫多組 {@link Queue}、{@link DirectExchange}
 * 與 {@link Binding} Bean 的樣板程式碼。下游僅需一行 {@code @Bean Declarables} 即可完成完整拓撲宣告：
 * <pre>{@code
 * @Bean
 * public Declarables orderDelayQueues() {
 *     return DelayQueueTopology.ttlPair("order.delay.ttl.queue", "order.delay.queue");
 * }
 * }</pre>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public final class DelayQueueTopology {

    private DelayQueueTopology() {
        throw new UnsupportedOperationException("DelayQueueTopology 為靜態工具類，禁止實例化");
    }

    /**
     * 建立標準「TTL 緩衝佇列 -> 預設 Direct Exchange -> 目標工作佇列」拓撲對
     *
     * @param ttlQueueName  延遲緩衝佇列名稱（無人消費，訊息依 expiration 倒數），不可為空
     * @param workQueueName 目標工作佇列名稱（由 {@link BaseEventListener} 監聽消費），不可為空
     * @return 可直接註冊為 Spring Bean 的 {@link Declarables}
     */
    public static Declarables ttlPair(String ttlQueueName, String workQueueName) {
        requireNonBlank(ttlQueueName, "ttlQueueName");
        requireNonBlank(workQueueName, "workQueueName");

        Queue ttlQueue = QueueBuilder.durable(ttlQueueName)
                .deadLetterExchange("")
                .deadLetterRoutingKey(workQueueName)
                .build();
        Queue workQueue = QueueBuilder.durable(workQueueName).build();

        return new Declarables(ttlQueue, workQueue);
    }

    /**
     * 建立含自訂死信交換機（DLX）之完整延遲拓撲（TTL 緩衝佇列 + DLX DirectExchange + 工作佇列 + Binding）
     *
     * @param ttlQueueName         延遲緩衝佇列名稱，不可為空
     * @param workQueueName        目標工作佇列名稱，不可為空
     * @param deadLetterExchange   死信交換機名稱，不可為空
     * @param deadLetterRoutingKey 死信路由鍵，不可為空
     * @return 可直接註冊為 Spring Bean 的 {@link Declarables}
     */
    public static Declarables ttlPair(
            String ttlQueueName,
            String workQueueName,
            String deadLetterExchange,
            String deadLetterRoutingKey) {
        requireNonBlank(ttlQueueName, "ttlQueueName");
        requireNonBlank(workQueueName, "workQueueName");
        requireNonBlank(deadLetterExchange, "deadLetterExchange");
        requireNonBlank(deadLetterRoutingKey, "deadLetterRoutingKey");

        DirectExchange dlx = new DirectExchange(deadLetterExchange, true, false);
        Queue workQueue = QueueBuilder.durable(workQueueName).build();
        Binding binding = BindingBuilder.bind(workQueue).to(dlx).with(deadLetterRoutingKey);
        Queue ttlQueue = QueueBuilder.durable(ttlQueueName)
                .deadLetterExchange(deadLetterExchange)
                .deadLetterRoutingKey(deadLetterRoutingKey)
                .build();

        return new Declarables(dlx, workQueue, binding, ttlQueue);
    }

    private static void requireNonBlank(String value, String paramName) {
        Objects.requireNonNull(value, paramName + " 不得為 null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(paramName + " 不得為空白");
        }
    }
}
