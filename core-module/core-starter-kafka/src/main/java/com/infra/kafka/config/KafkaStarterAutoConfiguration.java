package com.infra.kafka.config;

import com.infra.common.port.messaging.DomainEventPublisherPort;
import com.infra.common.port.messaging.MessagePublisherPort;
import com.infra.kafka.adapter.KafkaDomainEventPublisherAdapter;
import com.infra.kafka.adapter.KafkaMessagePublisherAdapter;
import com.infra.kafka.template.InfraKafkaTemplate;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Apache Kafka Starter 自動裝配入口類別 (Auto-Configuration Entrypoint)
 * <p>
 * <b>【架構定位】</b><br>
 * 本配置類別為 {@code core-starter-kafka} 的核心裝配樞紐，遵循 Spring Boot 3.x / 4.x 之
 * {@link AutoConfiguration} 標準規範，並透過
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}
 * 達成微服務引入時的「零配置即用（Out-of-the-box）」。
 * </p>
 * <p>
 * <b>【條件裝配規則 (Conditional Rules)】</b>
 * <ul>
 *   <li>{@link ConditionalOnClass}：僅在 Classpath 中存在 Spring Kafka 的 {@link KafkaTemplate} 時觸發裝配。</li>
 *   <li>{@link ConditionalOnProperty}：讀取前綴 {@code infra.kafka.enabled}，預設值為 {@code true}。
 *       若下游微服務設定為 {@code false}，則完整停用本模組，釋放資源。</li>
 *   <li>{@link EnableConfigurationProperties}：自動綁定並註冊 {@link InfraKafkaProperties} 外部化屬性物件。</li>
 * </ul>
 * </p>
 * <p>
 * <b>【導出之核心 Bean 與語意區分】</b>
 * <ul>
 *   <li>{@link InfraKafkaTemplate}：增強型底層發送模板，負責 MDC TraceId 透傳與回呼記錄。</li>
 *   <li>{@link DomainEventPublisherPort}：專用於 <b>DDD 領域事件</b>發布，嚴格約束傳入 {@link com.infra.common.model.DomainEvent}，
 *       並自動提取聚合根識別碼映射為 Kafka 分區鍵。</li>
 *   <li>{@link MessagePublisherPort}：專用於 <b>常規訊息/系統通知/日誌</b>發布，支援任意 Object 載荷，保持邊界開放性。</li>
 * </ul>
 * 所有 Bean 均宣告 {@link ConditionalOnMissingBean}，允許業務微服務在特殊情境下提供自訂實作加以覆蓋。
 * </p>
 *
 * @author Infra Architecture Team
 * @since 1.0.0
 * @see com.infra.kafka.template.InfraKafkaTemplate
 * @see com.infra.common.port.messaging.DomainEventPublisherPort
 * @see com.infra.common.port.messaging.MessagePublisherPort
 * @see com.infra.kafka.config.InfraKafkaProperties
 */
@AutoConfiguration
@AutoConfigureAfter(name = {
        "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration",
        "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration"
})
@ConditionalOnClass(KafkaTemplate.class)
@ConditionalOnProperty(prefix = "infra.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(InfraKafkaProperties.class)
public class KafkaStarterAutoConfiguration {

    /**
     * 註冊增強型 Kafka 發送模板 Bean
     *
     * @param kafkaTemplate 由 Spring Boot 官方 spring-kafka 自動配置所建立的原生模板實例
     * @return 具備 TraceId 透傳與回呼日誌追蹤能力之 {@link InfraKafkaTemplate}
     */
    @Bean
    @ConditionalOnMissingBean
    public InfraKafkaTemplate infraKafkaTemplate(KafkaTemplate<?, ?> kafkaTemplate) {
        return new InfraKafkaTemplate(kafkaTemplate);
    }

    /**
     * 註冊 DDD 領域事件專用發布適配器 Bean (實作 {@link DomainEventPublisherPort})
     * <p>
     * <b>核心機制：</b>
     * 專門處理繼承或實作 {@link com.infra.common.model.DomainEvent} 的領域事件，
     * 內部自動將事件之 {@code targetId}（如 orderId, userId）映射為 Kafka Partition Key，
     * 從架構層級根本解決業務層遺漏指定分區鍵所導致的同聚合事件亂序消費問題。
     * </p>
     *
     * @param infraKafkaTemplate 底層增強發送模板
     * @return 領域事件專用發布器適配器實例
     */
    @Bean
    @ConditionalOnMissingBean(DomainEventPublisherPort.class)
    public DomainEventPublisherPort domainEventPublisherPort(InfraKafkaTemplate infraKafkaTemplate) {
        return new KafkaDomainEventPublisherAdapter(infraKafkaTemplate);
    }

    /**
     * 註冊常規訊息通用發布適配器 Bean (實作 {@link MessagePublisherPort})
     * <p>
     * <b>核心機制：</b>
     * 專門處理非 DDD 領域事件之資料串流（如系統健康廣播、跨系統數據同步、日誌推送等）。
     * 接受任意 {@link Object} 載荷，保持最高通用性，不強迫非領域資料繼承特定基類。
     * </p>
     *
     * @param infraKafkaTemplate 底層增強發送模板
     * @return 通用訊息發布器適配器實例
     */
    @Bean
    @ConditionalOnMissingBean(MessagePublisherPort.class)
    public MessagePublisherPort messagePublisherPort(InfraKafkaTemplate infraKafkaTemplate) {
        return new KafkaMessagePublisherAdapter(infraKafkaTemplate);
    }
}
