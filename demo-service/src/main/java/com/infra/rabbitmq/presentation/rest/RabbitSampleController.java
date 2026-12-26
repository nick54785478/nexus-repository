package com.infra.rabbitmq.presentation.rest;

import com.blcpgt.sdk.core.model.ApiResponse;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.config.RabbitSdkProperties;
import com.infra.rabbitmq.application.contract.DelaySampleDispatchedResult;
import com.infra.rabbitmq.application.port.in.DispatchDelaySampleUseCase;
import com.infra.rabbitmq.presentation.assembler.RabbitSampleResourceAssembler;
import com.infra.rabbitmq.presentation.resource.in.DispatchDelaySampleResource;
import com.infra.rabbitmq.presentation.resource.out.DelaySampleDispatchedResource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * RabbitMQ SDK 獨立測試範例控制器 (RabbitMQ Sample Controller - Inbound Adapter)
 * <p>
 * 位於獨立的 {@code com.infra.rabbitmq} 模組套件下，提供以下端點以驗證 {@code blcpgt-infra-starter-rabbitmq}：
 * <ul>
 *   <li>{@code POST /api/v1/rabbitmq-sample/event}：直接投遞純業務 {@code BaseEvent}</li>
 *   <li>{@code POST /api/v1/rabbitmq-sample/envelope}：封裝為 {@code DelayTaskEnvelope} 投遞</li>
 *   <li>{@code GET  /api/v1/rabbitmq-sample/protocol}：檢視當前啟用的協議版本（AMQP 0.9.1 / AMQP 1.0）與 Adapter 實作</li>
 * </ul>
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@Tag(name = "4. RabbitMQ Sample 獨立測試範例 (com.infra.rabbitmq)", description = "獨立驗證 blcpgt-infra-starter-rabbitmq 雙協議 (AMQP 0.9.1 / 1.0)、BaseEvent 與 DelayTaskEnvelope 投遞")
@RestController
@RequestMapping("/api/v1/rabbitmq-sample")
public class RabbitSampleController {

    private final DispatchDelaySampleUseCase dispatchDelaySampleUseCase;
    private final RabbitSampleResourceAssembler resourceAssembler;
    private final RabbitDelayPublisher rabbitDelayPublisher;
    private final RabbitSdkProperties rabbitSdkProperties;

    public RabbitSampleController(
            DispatchDelaySampleUseCase dispatchDelaySampleUseCase,
            RabbitSampleResourceAssembler resourceAssembler,
            RabbitDelayPublisher rabbitDelayPublisher,
            RabbitSdkProperties rabbitSdkProperties) {
        this.dispatchDelaySampleUseCase = dispatchDelaySampleUseCase;
        this.resourceAssembler = resourceAssembler;
        this.rabbitDelayPublisher = rabbitDelayPublisher;
        this.rabbitSdkProperties = rabbitSdkProperties;
    }

    /**
     * 直接以純業務 {@code BaseEvent} 投遞延遲範例訊息
     *
     * @param request 請求載體
     * @return 統一 API 回應
     */
    @Operation(summary = "投遞 BaseEvent 延遲範例訊息", description = "直接以實作 core.BaseEvent 的領域事件投遞至 sample.delay.ttl.queue")
    @PostMapping("/event")
    public ApiResponse<DelaySampleDispatchedResource> dispatchBaseEvent(
            @RequestBody DispatchDelaySampleResource request) {
        DelaySampleDispatchedResult result = dispatchDelaySampleUseCase.dispatch(
                resourceAssembler.toCommand(request, false)
        );
        return ApiResponse.success(resourceAssembler.toResource(result));
    }

    /**
     * 以標準外殼 {@code DelayTaskEnvelope} 投遞延遲範例訊息
     *
     * @param request 請求載體
     * @return 統一 API 回應
     */
    @Operation(summary = "投遞 DelayTaskEnvelope 延遲範例訊息", description = "以標準延遲外殼 DelayTaskEnvelope 包裝事件並自動讀取延遲時長投遞")
    @PostMapping("/envelope")
    public ApiResponse<DelaySampleDispatchedResource> dispatchEnvelope(
            @RequestBody DispatchDelaySampleResource request) {
        DelaySampleDispatchedResult result = dispatchDelaySampleUseCase.dispatch(
                resourceAssembler.toCommand(request, true)
        );
        return ApiResponse.success(resourceAssembler.toResource(result));
    }

    /**
     * 查詢當前裝配的 RabbitMQ 協議與 SDK 實作狀態
     *
     * @return 當前協議、外掛模式與實際 Adapter 類別資訊
     */
    @Operation(summary = "查詢當前 RabbitMQ SDK 協議狀態", description = "檢視 blcpgt.rabbitmq.protocol 與實際注入的 RabbitDelayPublisher Adapter 實作")
    @GetMapping("/protocol")
    public ApiResponse<Map<String, Object>> getActiveProtocol() {
        return ApiResponse.success(Map.of(
                "protocol", rabbitSdkProperties.getProtocol().name(),
                "pluginMode", rabbitSdkProperties.isPluginMode(),
                "adapterClass", rabbitDelayPublisher.getClass().getName()
        ));
    }
}
