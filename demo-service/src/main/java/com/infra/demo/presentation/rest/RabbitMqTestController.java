package com.infra.demo.presentation.rest;

import com.blcpgt.sdk.core.model.ApiResponse;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.infra.demo.config.RabbitMqConfig;
import com.infra.demo.presentation.resource.in.SendDelayMessageResource;
import com.infra.demo.presentation.resource.out.DelayMessageSentResource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * RabbitMQ 切片專屬測試控制器 (RabbitMQ Test Controller - Inbound Adapter)
 * <p>
 * <b>【架構定位】</b><br>
 * 位於表現層 ({@code presentation/rest/})，直接注入並驗證中台切片 {@code blcpgt-infra-starter-rabbitmq} 之 {@link RabbitDelayPublisher}，
 * 供開發者與架構師獨立驗證 RabbitMQ TTL/DLX 延遲死信調度能力，與業務任務控制器徹底解耦。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Tag(name = "3. RabbitMQ 切片獨立測試 API (blcpgt-infra-starter-rabbitmq 驗證)", description = "測試 RabbitMQ 死信延遲佇列 (TTL+DLX) 訊息排程與非同步投遞能力")
@RestController
@RequestMapping("/api/v1/rabbitmq-test")
public class RabbitMqTestController {

    /**
     * RabbitMQ 延遲測試事件載荷 (實作共用 {@link BaseEvent} 契約)
     */
    public record DelayTestDispatchedEvent(
            String bizId,
            String content,
            long sentAt,
            long delaySeconds
    ) implements BaseEvent {
    }

    private final RabbitDelayPublisher delayQueuePublisherPort;

    public RabbitMqTestController(RabbitDelayPublisher delayQueuePublisherPort) {
        this.delayQueuePublisherPort = delayQueuePublisherPort;
    }

    /**
     * 發送延遲測試訊息至 RabbitMQ
     *
     * @param request 發送延遲訊息請求載體
     * @return 發送結果封裝
     */
    @Operation(summary = "發送延遲測試訊息至 RabbitMQ", description = "測試 RabbitMQ 死信延遲佇列 (TTL/DLX)，投遞至緩衝佇列並於指定 delaySeconds 秒後死信轉發至工作隊列觸發消費")
    @PostMapping("/delay-message")
    public ApiResponse<DelayMessageSentResource> sendDelayMessage(@RequestBody SendDelayMessageResource request) {
        String bizId = (request.bizId() != null && !request.bizId().isBlank())
                ? request.bizId()
                : "TEST-" + System.currentTimeMillis();

        String content = (request.content() != null && !request.content().isBlank())
                ? request.content()
                : "RabbitMQ 延遲調度測試內容";

        long delaySeconds = request.delaySeconds() > 0 ? request.delaySeconds() : 10L;
        long delayMillis = delaySeconds * 1000L;

        DelayTestDispatchedEvent event = new DelayTestDispatchedEvent(
                bizId,
                content,
                System.currentTimeMillis(),
                delaySeconds
        );

        // 投遞實作 BaseEvent 之事件至 TTL 緩衝佇列，倒數結束後由 RabbitMQ DLX 自動轉發至 demo.delay.queue
        delayQueuePublisherPort.publishDelayed(RabbitMqConfig.DELAY_TTL_QUEUE, event, delayMillis);

        DelayMessageSentResource resource = new DelayMessageSentResource(
                bizId,
                delaySeconds,
                String.format("延遲訊息已成功投遞至 RabbitMQ TTL 緩衝佇列，將於 %d 秒後自動到期死信轉發至工作佇列觸發消費", delaySeconds)
        );

        return ApiResponse.success(resource);
    }
}
