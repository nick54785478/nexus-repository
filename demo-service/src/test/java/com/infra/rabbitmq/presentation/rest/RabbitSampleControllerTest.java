package com.infra.rabbitmq.presentation.rest;

import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.config.RabbitSdkProperties;
import com.blcpgt.sdk.web.infra.advice.GlobalExceptionHandler;
import com.infra.rabbitmq.application.contract.DelaySampleDispatchedResult;
import com.infra.rabbitmq.application.contract.DispatchDelaySampleCommand;
import com.infra.rabbitmq.application.port.in.DispatchDelaySampleUseCase;
import com.infra.rabbitmq.presentation.assembler.RabbitSampleResourceAssembler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RabbitMQ Sample REST 控制器單元測試
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitSampleController 單元測試 (com.infra.rabbitmq)")
class RabbitSampleControllerTest {

    private MockMvc mockMvc;

    @Mock
    private DispatchDelaySampleUseCase dispatchDelaySampleUseCase;

    @Mock
    private RabbitDelayPublisher rabbitDelayPublisher;

    private RabbitSdkProperties properties;

    @BeforeEach
    void setUp() {
        properties = new RabbitSdkProperties();
        RabbitSampleController controller = new RabbitSampleController(
                dispatchDelaySampleUseCase,
                new RabbitSampleResourceAssembler(),
                rabbitDelayPublisher,
                properties
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    /**
     * Feature: RabbitMQ Sample API - BaseEvent 延遲投遞
     * Scenario: 呼叫 POST /api/v1/rabbitmq-sample/event 成功回傳派發資訊
     * Given UseCase 回傳 BASE_EVENT 派發結果
     * When 發送 POST /api/v1/rabbitmq-sample/event
     * Then 應回傳 HTTP 200 與正確的 bizId、dispatchMode 與 protocol
     */
    @Test
    @DisplayName("POST /api/v1/rabbitmq-sample/event 投遞 BaseEvent 成功")
    void shouldDispatchBaseEventViaRest() throws Exception {
        when(dispatchDelaySampleUseCase.dispatch(any(DispatchDelaySampleCommand.class)))
                .thenReturn(new DelaySampleDispatchedResult(
                        "ORD-SAMPLE-001", 5L, "AMQP_0_9_1", "RabbitDelayPublisherImpl", "BASE_EVENT", "ok"
                ));

        mockMvc.perform(post("/api/v1/rabbitmq-sample/event")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "bizId": "ORD-SAMPLE-001",
                                    "content": "測試事件",
                                    "delaySeconds": 5
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.bizId").value("ORD-SAMPLE-001"))
                .andExpect(jsonPath("$.data.dispatchMode").value("BASE_EVENT"))
                .andExpect(jsonPath("$.data.protocol").value("AMQP_0_9_1"));
    }

    /**
     * Feature: RabbitMQ Sample API - DelayTaskEnvelope 延遲投遞
     * Scenario: 呼叫 POST /api/v1/rabbitmq-sample/envelope 成功回傳外殼派發資訊
     * Given UseCase 回傳 DELAY_TASK_ENVELOPE 派發結果
     * When 發送 POST /api/v1/rabbitmq-sample/envelope
     * Then 應回傳 HTTP 200 且 dispatchMode 為 DELAY_TASK_ENVELOPE
     */
    @Test
    @DisplayName("POST /api/v1/rabbitmq-sample/envelope 投遞 DelayTaskEnvelope 成功")
    void shouldDispatchEnvelopeViaRest() throws Exception {
        when(dispatchDelaySampleUseCase.dispatch(any(DispatchDelaySampleCommand.class)))
                .thenReturn(new DelaySampleDispatchedResult(
                        "ORD-SAMPLE-002", 8L, "AMQP_1_0", "RabbitAmqp10DelayPublisherImpl", "DELAY_TASK_ENVELOPE", "ok"
                ));

        mockMvc.perform(post("/api/v1/rabbitmq-sample/envelope")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "bizId": "ORD-SAMPLE-002",
                                    "content": "測試外殼",
                                    "delaySeconds": 8
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.dispatchMode").value("DELAY_TASK_ENVELOPE"))
                .andExpect(jsonPath("$.data.protocol").value("AMQP_1_0"));
    }

    /**
     * Feature: RabbitMQ Sample API - 查詢當前啟用協議狀態
     * Scenario: 呼叫 GET /api/v1/rabbitmq-sample/protocol 檢視協議與外掛設定
     * Given RabbitSdkProperties 設定為預設 AMQP_0_9_1 與 pluginMode=false
     * When 發送 GET /api/v1/rabbitmq-sample/protocol
     * Then 應回傳 HTTP 200 並正確揭露 protocol 與 pluginMode
     */
    @Test
    @DisplayName("GET /api/v1/rabbitmq-sample/protocol 查詢當前協議狀態成功")
    void shouldReturnActiveProtocolStatus() throws Exception {
        mockMvc.perform(get("/api/v1/rabbitmq-sample/protocol"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.protocol").value("AMQP_0_9_1"))
                .andExpect(jsonPath("$.data.pluginMode").value(false));
    }
}
