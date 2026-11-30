package com.infra.rabbitmq.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * RabbitMQ Starter 參數配置定義
 * 伺服器連線與憑證交由下游業務微服務於 spring.rabbitmq 定義
 */
@Data
@ConfigurationProperties(prefix = "infra.rabbitmq")
public class InfraRabbitProperties {

    /**
     * 是否啟用 Infra RabbitMQ 模組
     */
    private boolean enabled = true;

    /**
     * 預設死信交換機名稱 (DLX)
     */
    private String deadLetterExchange = "dlx.direct";

    /**
     * 預設死信佇列名稱 (DLQ)
     */
    private String deadLetterQueue = "dlx.queue";

    /**
     * 是否開啟 RabbitMQ 延遲訊息插件 (x-delayed-message) 模式
     */
    private boolean pluginMode = false;
}
