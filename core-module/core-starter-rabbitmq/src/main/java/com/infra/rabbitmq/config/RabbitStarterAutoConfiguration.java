package com.infra.rabbitmq.config;

import com.infra.common.port.messaging.DelayQueuePublisherPort;
import com.infra.rabbitmq.adapter.RabbitDelayQueuePublisherAdapter;
import com.infra.rabbitmq.template.InfraRabbitTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * RabbitMQ Starter 自動裝配入口類別 (RabbitMQ Auto-Configuration Entrypoint)
 * <p>
 * <b>【架構定位】</b><br>
 * 本配置類別為 {@code core-starter-rabbitmq} 的自動裝配核心樞紐，遵循 Spring Boot 3.x / 4.x 之
 * {@link AutoConfiguration} 標準規範，並透過
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}
 * 達成微服務引入時的「零配置即用（Out-of-the-box）」。
 * </p>
 * <p>
 * <b>【條件裝配規則 (Conditional Rules)】</b>
 * <ul>
 *   <li>{@link ConditionalOnClass}：僅在 Classpath 中存在 Spring AMQP 的 {@link RabbitTemplate} 時觸發裝配。</li>
 *   <li>{@link ConditionalOnProperty}：讀取前綴 {@code infra.rabbitmq.enabled}，預設值為 {@code true}。
 *       若下游微服務設定為 {@code false}，則完整停用本模組，釋放相關連線與記憶體資源。</li>
 *   <li>{@link EnableConfigurationProperties}：自動綁定並註冊 {@link InfraRabbitProperties} 外部化屬性物件。</li>
 * </ul>
 * </p>
 * <p>
 * <b>【導出之核心 Bean 與語意職責】</b>
 * <ul>
 *   <li>{@link InfraRabbitTemplate}：增強型底層延遲發送模板，負責訊息 TTL/死信交換機 (DLX) 或
 *       {@code x-delayed-message} 插件模式的屬性封裝，並自動將 SLF4J MDC {@code traceId} 寫入 AMQP 訊息標頭。</li>
 *   <li>{@link DelayQueuePublisherPort}：二次適配器（Secondary Adapter），導出
 *       {@link RabbitDelayQueuePublisherAdapter}，專門提供「定時觸發、訂單超時關閉、延遲任務調度」之語意化操作。</li>
 * </ul>
 * 所有導出的 Bean 均加上 {@link ConditionalOnMissingBean}，保留業務微服務自訂覆蓋的最高彈性。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 * @see com.infra.rabbitmq.template.InfraRabbitTemplate
 * @see com.infra.common.port.messaging.DelayQueuePublisherPort
 * @see com.infra.rabbitmq.config.InfraRabbitProperties
 */
@AutoConfiguration
@ConditionalOnClass(RabbitTemplate.class)
@ConditionalOnProperty(prefix = "infra.rabbitmq", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(InfraRabbitProperties.class)
public class RabbitStarterAutoConfiguration {

    /**
     * 註冊增強型 RabbitMQ 延遲發送模板 Bean
     *
     * @param rabbitTemplate 由 Spring Boot 官方 spring-boot-starter-amqp 自動配置所建立的原生模板實例
     * @param properties     外部化自訂配置屬性（支援死信交換機與延遲插件模式切換）
     * @return 具備 TTL 延遲設定與 TraceId 透傳能力之 {@link InfraRabbitTemplate}
     */
    @Bean
    @ConditionalOnMissingBean
    public InfraRabbitTemplate infraRabbitTemplate(RabbitTemplate rabbitTemplate, InfraRabbitProperties properties) {
        return new InfraRabbitTemplate(rabbitTemplate, properties);
    }

    /**
     * 註冊延遲佇列發布器適配器 Bean (實作 {@link DelayQueuePublisherPort})
     * <p>
     * <b>核心機制：</b>
     * 將延遲任務（如超時取消、定時檢查）委託給 {@link InfraRabbitTemplate} 投遞至具備 TTL 或死信隊列的 RabbitMQ 交換機，
     * 達成與 Kafka 高吞吐串流完全解耦之時間調度語意。
     * </p>
     *
     * @param infraRabbitTemplate 底層增強發送模板
     * @return 延遲任務專用發布適配器實例
     */
    @Bean
    @ConditionalOnMissingBean(DelayQueuePublisherPort.class)
    public DelayQueuePublisherPort delayQueuePublisherPort(InfraRabbitTemplate infraRabbitTemplate) {
        return new RabbitDelayQueuePublisherAdapter(infraRabbitTemplate);
    }
}
