package com.blcpgt.sdk.kafka.config;

import com.blcpgt.sdk.kafka.application.port.KafkaMessagePublisher;
import com.blcpgt.sdk.kafka.infra.adapter.KafkaMessagePublisherImpl;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Kafka SDK 自動裝配入口類別 (Auto-Configuration Entrypoint)
 * <p>
 * <b>【自動裝配條件】</b>
 * <ul>
 *   <li>{@link ConditionalOnClass}：僅在 Classpath 存在 {@link KafkaTemplate} 與 Jackson {@link ObjectMapper} 時啟用。</li>
 *   <li>{@link ConditionalOnProperty}：受 {@code blcpgt.kafka.enabled} 控制（預設 {@code true}）。</li>
 *   <li>{@link ConditionalOnMissingBean}：僅在下游微服務未自訂 {@link KafkaMessagePublisher} Bean 時註冊預設實作。</li>
 *   <li><b>Jackson 自動複用</b>：優先複用 Spring 容器內已配置之 {@link ObjectMapper} Bean，若容器未提供則自動建立標準 {@link JsonMapper} 實例。</li>
 * </ul>
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@AutoConfiguration(after = {KafkaAutoConfiguration.class, JacksonAutoConfiguration.class})
@ConditionalOnClass({KafkaTemplate.class, ObjectMapper.class})
@ConditionalOnProperty(prefix = "blcpgt.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(KafkaSdkProperties.class)
public class KafkaSdkAutoConfiguration {

    /**
     * 註冊預設的 {@link KafkaMessagePublisher} Bean
     *
     * @param kafkaTemplate        Spring Boot 自動配置的原生 {@link KafkaTemplate}
     * @param properties           Kafka SDK 外部化配置屬性
     * @param objectMapperProvider Spring 容器內的 Jackson 3 {@link ObjectMapper}（無則建立預設 {@link JsonMapper}）
     * @return {@link KafkaMessagePublisherImpl} 預設實作
     */
    @Bean
    @ConditionalOnMissingBean(KafkaMessagePublisher.class)
    public KafkaMessagePublisher kafkaMessagePublisher(
            KafkaTemplate<?, ?> kafkaTemplate,
            KafkaSdkProperties properties,
            ObjectProvider<ObjectMapper> objectMapperProvider) {
        ObjectMapper objectMapper = objectMapperProvider.getIfAvailable(() -> JsonMapper.builder().build());
        return new KafkaMessagePublisherImpl(kafkaTemplate, properties, objectMapper);
    }
}
