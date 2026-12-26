package com.infra.demo.presentation.rest;

import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.web.infra.advice.GlobalExceptionHandler;
import com.infra.demo.config.RabbitMqConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RabbitMQ 測試控制器單元測試 (RabbitMQ Test Controller Tests)
 * <p>
 * <b>【測試規範遵循】</b><br>
 * 遵循 AGENTS.md 規範：使用 Gherkin 語法撰寫業務情境描述。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RabbitMqTestController 單元測試 (blcpgt-infra-starter-rabbitmq 驗證)")
class RabbitMqTestControllerTest {

    private MockMvc mockMvc;

    @Mock
    private RabbitDelayPublisher delayQueuePublisherPort;

    @BeforeEach
    void setUp() {
        RabbitMqTestController controller = new RabbitMqTestController(delayQueuePublisherPort);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    /**
     * Feature: RabbitMQ 延遲死信佇列投遞測試
     * Scenario: 呼叫發送延遲訊息 API 成功投遞至 RabbitMQ TTL 緩衝佇列
     * Given 使用者指定業務標識 "ORDER-999"、內容與延遲 15 秒
     * When 呼叫 POST /api/v1/rabbitmq-test/delay-message
     * Then 回傳 200 OK 且包含正確的業務標識與秒數，且底層 RabbitDelayPublisher 收到 15000 毫秒之投遞請求
     */
    @Test
    @DisplayName("POST /api/v1/rabbitmq-test/delay-message 發送延遲訊息成功")
    void testSendDelayMessageEndpoint() throws Exception {
        String json = """
                {
                    "bizId": "ORDER-999",
                    "content": "訂單超時關閉測試",
                    "delaySeconds": 15
                }
                """;

        mockMvc.perform(post("/api/v1/rabbitmq-test/delay-message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.bizId").value("ORDER-999"))
                .andExpect(jsonPath("$.data.delaySeconds").value(15))
                .andExpect(jsonPath("$.data.status").value(containsString("15 秒")));

        verify(delayQueuePublisherPort).publishDelayed(eq(RabbitMqConfig.DELAY_TTL_QUEUE), any(BaseEvent.class), eq(15000L));
    }
}
