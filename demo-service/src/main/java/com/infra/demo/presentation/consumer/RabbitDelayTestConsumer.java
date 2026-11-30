package com.infra.demo.presentation.consumer;

import com.infra.demo.config.RabbitMqConfig;
import com.infra.rabbitmq.template.InfraRabbitTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * RabbitMQ 延遲佇列測試消費端 (RabbitMQ Delay Queue Test Consumer - Inbound Adapter)
 * <p>
 * <b>【六角架構定位】</b><br>
 * 位於表現層 ({@code presentation/consumer/})，作為驅動端配接器 (Inbound Adapter)。<br>
 * 監聽 RabbitMQ 目標工作佇列 {@value RabbitMqConfig#DELAY_WORK_QUEUE}。
 * 當訊息於 TTL 緩衝佇列完成倒數並經由 DLX 轉發後，本消費端接收訊息並輸出結構化日誌，
 * 達成「時間延遲調度 (TTL + DLX)」的完整閉環驗證。
 * </p>
 * <p>
 * <b>【分散式鏈路追蹤】</b><br>
 * 自動從 AMQP MessageProperties 標頭提取 {@code X-Trace-Id} 注入 SLF4J {@link MDC}，實現全鏈路可觀測性。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Component
public class RabbitDelayTestConsumer {

    private static final Logger log = LoggerFactory.getLogger(RabbitDelayTestConsumer.class);

    /**
     * 監聽並消費延遲到期訊息
     *
     * @param payload 延遲任務載荷 (包含 bizId, content, sentAt, delaySeconds)
     * @param traceId 來自 AMQP 標頭之分散式追蹤碼 (X-Trace-Id)
     */
    @RabbitListener(queues = RabbitMqConfig.DELAY_WORK_QUEUE)
    public void onDelayMessageReceived(@Payload Map<String, Object> payload,
                                       @Header(name = InfraRabbitTemplate.TRACE_HEADER, required = false) String traceId) {
        if (traceId != null && !traceId.isBlank()) {
            MDC.put("traceId", traceId);
        }

        try {
            log.info("[RabbitMQ-Consumer] ⏰ 成功接收到延遲到期訊息！BizId=[{}], 內容=[{}], 延遲時長=[{}秒], TraceId=[{}]",
                    payload.get("bizId"),
                    payload.get("content"),
                    payload.get("delaySeconds"),
                    traceId);
        } finally {
            MDC.remove("traceId");
        }
    }
}
