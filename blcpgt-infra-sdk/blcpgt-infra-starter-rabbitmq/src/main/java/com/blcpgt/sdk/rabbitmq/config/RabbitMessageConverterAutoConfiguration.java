package com.blcpgt.sdk.rabbitmq.config;

import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.json.JsonMapper;

/**
 * RabbitMQ Jackson 3 {@link MessageConverter} 自動裝配入口
 * <p>
 * 明確排列於 {@link JacksonAutoConfiguration} 之後、{@link RabbitAutoConfiguration} 之前執行，
 * 確保 Spring Boot 建立 {@code RabbitTemplate} 與 {@code SimpleRabbitListenerContainerFactory} 時，
 * 直接自動注入基於 Jackson 3 的 {@link JacksonJsonMessageConverter}（取代已棄用的 {@code Jackson2JsonMessageConverter}），
 * 與 {@code BaseEventListener} 形成零配置 JSON 閉環。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@AutoConfiguration(after = JacksonAutoConfiguration.class, before = RabbitAutoConfiguration.class)
@ConditionalOnClass({JacksonJsonMessageConverter.class, JsonMapper.class})
@ConditionalOnProperty(prefix = "blcpgt.rabbitmq", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitMessageConverterAutoConfiguration {

    /**
     * 註冊預設的 Jackson 3 {@link JacksonJsonMessageConverter}（優先複用容器內單例 {@link JsonMapper}）
     *
     * @param jsonMapperProvider Spring Boot 自動配置之單例 {@link JsonMapper} 提供者
     * @return {@link JacksonJsonMessageConverter}
     */
    @Bean
    @ConditionalOnMissingBean(MessageConverter.class)
    public MessageConverter rabbitJacksonJsonMessageConverter(ObjectProvider<JsonMapper> jsonMapperProvider) {
        JsonMapper jsonMapper = jsonMapperProvider.getIfAvailable(() -> JsonMapper.builder().build());
        return new JacksonJsonMessageConverter(jsonMapper);
    }
}
