package com.blcpgt.sdk.kafka.iface;

import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.kafka.application.contract.EventMessage;
import com.blcpgt.sdk.kafka.application.port.KafkaMessagePublisher;
import com.blcpgt.sdk.kafka.infra.adapter.KafkaMessagePublisherImpl;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.ResolvableType;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.util.ClassUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * 通用事件消費基底抽象類 (內建 {@link KafkaListener} + Template Method Pattern + 冪等擴充預留)
 * <p>
 * 下游子系統 Consumer 僅需繼承本類並實作 {@link #getTopic()} 與 {@link #handle(EventMessage)}，
 * 即可零樣板自動掛載 Kafka 監聽、Jackson 3 JSON 反序列化、MDC {@code traceId} 還原／清理，
 * 並預留 {@link #isDuplicate} 與 {@link #markProcessed} 冪等擴充點。
 * </p>
 *
 * @param <E> 實作 {@link BaseEvent} 的業務事件型別
 */
public abstract class BaseEventHandler<E extends BaseEvent> {

    private static final String TRACE_ID_KEY = "traceId";

    private static final Logger log = LoggerFactory.getLogger(BaseEventHandler.class);

    private final ObjectMapper objectMapper;
    private final JavaType messageType;

    /**
     * 自動解析泛型 {@code E} 建構子
     */
    protected BaseEventHandler(ObjectMapper objectMapper) {
        this(objectMapper, null);
    }

    /**
     * 顯式指定事件型別建構子
     */
    @SuppressWarnings("unchecked")
    protected BaseEventHandler(ObjectMapper objectMapper, Class<E> eventClass) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper 不得為 null");
        Class<E> targetClass = eventClass != null ? eventClass
                : (Class<E>) ResolvableType
                        .forClass(getClass()).as(BaseEventHandler.class).getGeneric(0).resolve();
        if (targetClass == null || !BaseEvent.class.isAssignableFrom(targetClass)) {
            throw new IllegalStateException("無法解析事件型別 E，請指定 eventClass: " + getClass().getName());
        }
        this.messageType = this.objectMapper.getTypeFactory()
                .constructParametricType(EventMessage.class, targetClass);
    }

    /**
     * 指定訂閱之目標 Topic 名稱（供 {@link KafkaListener} SpEL {@code #{__listener.topic}}
     * 動態綁定）
     *
     * @return 目標 Kafka Topic 名稱
     */
    public abstract String getTopic();

    /**
     * 指定 Consumer Group ID（可選覆寫；預設回傳 {@code null} 時自動採用
     * {@code spring.kafka.consumer.group-id}）
     *
     * @return 自訂 Group ID，或 {@code null} 以使用全域設定
     */
    public String getGroupId() {
        return null;
    }

    /**
     * 指定 Listener 容器唯一識別碼（預設採去代理後的子類簡名，避免同應用多個子類 ID 衝突）
     *
     * @return 唯一 Listener ID
     */
    public String getListenerId() {
        return ClassUtils.getUserClass(getClass()).getSimpleName();
    }

    /**
     * 內建 Kafka 監聽入口：透過 SpEL 動態綁定子類 {@code topic} / {@code groupId} /
     * {@code listenerId}，
     * 並自動委派予 {@link #process(String, byte[])} 執行 Template Method 全流程。
     */
    @KafkaListener(id = "#{__listener.listenerId}", idIsGroup = false, topics = "#{__listener.topic}", groupId = "#{__listener.groupId != null ? __listener.groupId : '${spring.kafka.consumer.group-id:default-group}'}")
    public void onMessage(
            @Payload String rawJson,
            @Header(name = KafkaMessagePublisher.TRACE_HEADER, required = false) byte[] traceIdHeader) {
        process(rawJson, traceIdHeader);
    }

    /**
     * Template Method 入口（由 JSON 內萃取 traceId）
     */
    public final void process(String rawJson) {
        process(rawJson, null);
    }

    /**
     * Template Method 核心骨架：反序列化 -> MDC 還原 -> 冪等檢查 -> 業務處理 -> 冪等標記 -> MDC 清理
     */
    public final void process(String rawJson, byte[] traceIdHeader) {
        EventMessage<E> message = deserialize(rawJson);
        String traceId = (traceIdHeader != null && traceIdHeader.length > 0)
                ? new String(traceIdHeader, StandardCharsets.UTF_8)
                : message.traceId();

        boolean mdcInjected = traceId != null && !traceId.isBlank();
        if (mdcInjected) {
            MDC.put(TRACE_ID_KEY, traceId);
        }
        try {
            if (isDuplicate(message)) {
                log.info("[EventHandler] 略過重複事件: EventId=[{}], EventType=[{}]",
                        message.eventId(), message.eventType());
                return;
            }
            handle(message);
            markProcessed(message);
        } finally {
            if (mdcInjected) {
                MDC.remove(TRACE_ID_KEY);
            }
        }
    }

    /**
     * 將 JSON 字串反序列化為 {@link EventMessage}
     */
    protected EventMessage<E> deserialize(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new IllegalArgumentException("事件 JSON 不得為空");
        }
        try {
            EventMessage<E> message = objectMapper.readValue(rawJson, messageType);
            if (message == null || message.payload() == null) {
                throw new IllegalArgumentException("事件 JSON 缺少有效 payload");
            }
            return message;
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("事件 JSON 反序列化失敗: " + ex.getMessage(), ex);
        }
    }

    /**
     * 冪等前置檢查（預設 false；回傳 true 則略過 handle）
     */
    protected boolean isDuplicate(EventMessage<E> message) {
        return false;
    }

    /**
     * 核心業務處理（子類必須實作）
     */
    protected abstract void handle(EventMessage<E> message);

    /**
     * 冪等完成標記（僅於 handle 成功後觸發）
     */
    protected void markProcessed(EventMessage<E> message) {
    }
}
