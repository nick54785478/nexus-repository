package com.blcpgt.sdk.rabbitmq.config;

import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitMessagePublisher;
import com.blcpgt.sdk.rabbitmq.iface.BaseEventListener;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091.RabbitDelayPublisherImpl;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091.RabbitMessagePublisherImpl;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp091.RabbitTemplateCallbackInitializer;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp10.RabbitAmqp10DelayPublisherImpl;
import com.blcpgt.sdk.rabbitmq.infra.adapter.amqp10.RabbitAmqp10MessagePublisherImpl;
import org.springframework.amqp.core.AmqpTemplate;
import org.springframework.amqp.rabbit.annotation.RabbitListenerConfigurer;
import org.springframework.amqp.rabbit.config.ContainerCustomizer;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerEndpoint;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.amqp.rabbitmq.client.AmqpConnectionFactory;
import org.springframework.amqp.rabbitmq.client.RabbitAmqpTemplate;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ SDK 自動裝配入口類別 (雙協議發布 + Confirm/Returns 觀測 + 零樣板消費 + 毒丸防護)
 * <p>
 * <b>【雙協議切換機制】</b>
 * <ul>
 *   <li><b>AMQP 0.9.1（預設）</b>：{@code blcpgt.rabbitmq.protocol=amqp-0-9-1}（或省略），
 *       裝配基於 {@link RabbitTemplate} 的 {@link RabbitDelayPublisherImpl}、{@link RabbitMessagePublisherImpl}
 *       與 {@link RabbitTemplateCallbackInitializer}。</li>
 *   <li><b>AMQP 1.0（RabbitMQ 4.x）</b>：{@code blcpgt.rabbitmq.protocol=amqp-1-0} 且下游引入
 *       {@code org.springframework.amqp:spring-rabbitmq-client}，
 *       裝配基於 {@link RabbitAmqpTemplate} 的 {@link RabbitAmqp10DelayPublisherImpl} 與 {@link RabbitAmqp10MessagePublisherImpl}。</li>
 * </ul>
 * 兩個協議分支隔離於獨立內部靜態配置類，確保未引入可選依賴 {@code spring-rabbitmq-client} 時零類載入異常。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
@AutoConfiguration(after = {RabbitMessageConverterAutoConfiguration.class, RabbitAutoConfiguration.class})
@ConditionalOnProperty(prefix = "blcpgt.rabbitmq", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(RabbitSdkProperties.class)
public class RabbitSdkAutoConfiguration {

    /**
     * AMQP 0.9.1 協議自動裝配分支（預設啟用，基於 {@link RabbitTemplate}）
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RabbitTemplate.class)
    @ConditionalOnBean(RabbitTemplate.class)
    @ConditionalOnProperty(
            prefix = "blcpgt.rabbitmq",
            name = "protocol",
            havingValue = "amqp-0-9-1",
            matchIfMissing = true
    )
    static class Amqp091Configuration {

        /**
         * 註冊預設的 AMQP 0.9.1 {@link RabbitDelayPublisher} Bean
         */
        @Bean
        @ConditionalOnMissingBean(RabbitDelayPublisher.class)
        public RabbitDelayPublisher rabbitDelayPublisher(
                RabbitTemplate rabbitTemplate,
                RabbitSdkProperties properties) {
            return new RabbitDelayPublisherImpl(rabbitTemplate, properties);
        }

        /**
         * 註冊預設的 AMQP 0.9.1 {@link RabbitMessagePublisher} Bean（即時路由發布與佇列直投）
         */
        @Bean
        @ConditionalOnMissingBean(RabbitMessagePublisher.class)
        public RabbitMessagePublisher rabbitMessagePublisher(RabbitTemplate rabbitTemplate) {
            return new RabbitMessagePublisherImpl(rabbitTemplate);
        }

        /**
         * 註冊 AMQP 0.9.1 {@code ConfirmCallback} 與 {@code ReturnsCallback} 觀測告警掛載器
         */
        @Bean
        @ConditionalOnMissingBean(RabbitTemplateCallbackInitializer.class)
        @ConditionalOnProperty(
                prefix = "blcpgt.rabbitmq",
                name = "confirm-callback-enabled",
                havingValue = "true",
                matchIfMissing = true
        )
        public RabbitTemplateCallbackInitializer rabbitTemplateCallbackInitializer(RabbitTemplate rabbitTemplate) {
            return new RabbitTemplateCallbackInitializer(rabbitTemplate);
        }
    }

    /**
     * RabbitMQ AMQP 1.0 協議自動裝配分支（透過 {@code blcpgt.rabbitmq.protocol=amqp-1-0} 切換，基於 {@code spring-rabbitmq-client}）
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RabbitAmqpTemplate.class)
    @ConditionalOnProperty(
            prefix = "blcpgt.rabbitmq",
            name = "protocol",
            havingValue = "amqp-1-0"
    )
    static class Amqp10Configuration {

        /**
         * 當下游已提供 {@link AmqpConnectionFactory} 但尚未註冊 {@link RabbitAmqpTemplate} 時自動建立預設模板
         */
        @Bean
        @ConditionalOnBean(AmqpConnectionFactory.class)
        @ConditionalOnMissingBean(RabbitAmqpTemplate.class)
        public RabbitAmqpTemplate rabbitAmqpTemplate(
                AmqpConnectionFactory connectionFactory,
                ObjectProvider<MessageConverter> messageConverterProvider) {
            RabbitAmqpTemplate template = new RabbitAmqpTemplate(connectionFactory);
            messageConverterProvider.ifUnique(template::setMessageConverter);
            return template;
        }

        /**
         * 註冊 AMQP 1.0 協議之 {@link RabbitDelayPublisher} Bean
         */
        @Bean
        @ConditionalOnBean(RabbitAmqpTemplate.class)
        @ConditionalOnMissingBean(RabbitDelayPublisher.class)
        public RabbitDelayPublisher rabbitAmqp10DelayPublisher(
                RabbitAmqpTemplate rabbitAmqpTemplate,
                RabbitSdkProperties properties) {
            return new RabbitAmqp10DelayPublisherImpl(rabbitAmqpTemplate, properties);
        }

        /**
         * 註冊 AMQP 1.0 協議之 {@link RabbitMessagePublisher} Bean（非同步即時路由發布與佇列直投）
         */
        @Bean
        @ConditionalOnBean(RabbitAmqpTemplate.class)
        @ConditionalOnMissingBean(RabbitMessagePublisher.class)
        public RabbitMessagePublisher rabbitAmqp10MessagePublisher(RabbitAmqpTemplate rabbitAmqpTemplate) {
            return new RabbitAmqp10MessagePublisherImpl(rabbitAmqpTemplate);
        }
    }

    /**
     * {@link BaseEventListener} 零樣板消費端自動註冊與毒丸防護分支
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RabbitListenerConfigurer.class)
    static class ListenerConfiguration {

        /**
         * 自動掃描容器內所有繼承 {@link BaseEventListener} 之子類 Bean，
         * 並依其 {@link BaseEventListener#getListenerId()} 與 {@link BaseEventListener#getQueue()} 註冊監聽端點。
         */
        @Bean
        @ConditionalOnMissingBean(name = "blcpgtRabbitEventListenerConfigurer")
        public RabbitListenerConfigurer blcpgtRabbitEventListenerConfigurer(
                ObjectProvider<BaseEventListener<?>> listenersProvider) {
            return registrar -> listenersProvider.orderedStream().forEach(listener -> {
                SimpleRabbitListenerEndpoint endpoint = new SimpleRabbitListenerEndpoint();
                endpoint.setId(listener.getListenerId());
                endpoint.setQueueNames(listener.getQueue());
                endpoint.setMessageListener(listener);
                registrar.registerEndpoint(endpoint);
            });
        }

        /**
         * 註冊消費端異常恢復器 ({@link MessageRecoverer})：
         * <ul>
         *   <li>{@code republishToDlq=true} 且容器存在 {@link AmqpTemplate}：自動裝配 {@link RepublishMessageRecoverer}
         *       將失敗訊息附帶異常堆疊標頭轉發至 {@code deadLetterExchange}。</li>
         *   <li>預設 ({@code republishToDlq=false})：裝配 {@link RejectAndDontRequeueRecoverer} 拒絕重入隊，避免毒丸無限死循環。</li>
         * </ul>
         */
        @Bean
        @ConditionalOnMissingBean(MessageRecoverer.class)
        @ConditionalOnProperty(
                prefix = "blcpgt.rabbitmq.recovery",
                name = "enabled",
                havingValue = "true",
                matchIfMissing = true
        )
        public MessageRecoverer rabbitMessageRecoverer(
                RabbitSdkProperties properties,
                ObjectProvider<AmqpTemplate> amqpTemplateProvider) {
            RabbitSdkProperties.Recovery recovery = properties.getRecovery();
            AmqpTemplate amqpTemplate = amqpTemplateProvider.getIfAvailable();
            if (recovery.isRepublishToDlq() && amqpTemplate != null) {
                String dlx = properties.getDeadLetterExchange();
                String dlqRoutingKey = recovery.getDeadLetterRoutingKey();
                if (dlqRoutingKey != null && !dlqRoutingKey.isBlank()) {
                    return new RepublishMessageRecoverer(amqpTemplate, dlx, dlqRoutingKey);
                }
                return new RepublishMessageRecoverer(amqpTemplate, dlx);
            }
            return new RejectAndDontRequeueRecoverer();
        }

        /**
         * 預設將 {@link SimpleMessageListenerContainer#setDefaultRequeueRejected(boolean)} 設為 {@code false}，
         * 防止未配置重試機制時發生毒丸訊息無限 requeue 死循環。
         */
        @Bean
        @ConditionalOnMissingBean(name = "blcpgtRabbitContainerCustomizer")
        @ConditionalOnProperty(
                prefix = "blcpgt.rabbitmq.recovery",
                name = "enabled",
                havingValue = "true",
                matchIfMissing = true
        )
        public ContainerCustomizer<SimpleMessageListenerContainer> blcpgtRabbitContainerCustomizer() {
            return container -> container.setDefaultRequeueRejected(false);
        }
    }
}
