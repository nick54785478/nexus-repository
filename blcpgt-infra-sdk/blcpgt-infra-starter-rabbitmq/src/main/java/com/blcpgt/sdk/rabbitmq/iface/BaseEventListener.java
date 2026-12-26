package com.blcpgt.sdk.rabbitmq.iface;

import com.blcpgt.sdk.core.constant.TraceConstants;
import com.blcpgt.sdk.core.model.BaseEvent;
import com.blcpgt.sdk.rabbitmq.application.contract.DelayTaskEnvelope;
import com.blcpgt.sdk.rabbitmq.application.port.RabbitDelayPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageListener;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.core.ResolvableType;
import org.springframework.util.ClassUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * RabbitMQ 通用事件消費基底抽象類 (自動註冊 {@code RabbitListenerConfigurer} + Template Method Pattern + 冪等擴充預留)
 * <p>
 * <b>【架構定位與零樣板設計】</b><br>
 * 與 {@code blcpgt-infra-starter-kafka} 的 {@code BaseEventHandler} 採一致的開發體驗：
 * 下游子系統 Consumer 僅需加上 {@code @Component}、繼承本類並實作 {@link #getQueue()} 與 {@link #handle(BaseEvent)}，
 * {@code RabbitSdkAutoConfiguration} 將自動透過 Spring AMQP 官方 {@code RabbitListenerConfigurer}
 * 掃描並掛載監聽容器，無須重複撰寫 {@code @RabbitListener}、JSON 反序列化、{@link MDC} 還原與清理等樣板程式碼。<br>
 * 同時支援：
 * <ul>
 *   <li><b>純業務事件</b>：如 {@code extends BaseEventListener<OrderTimeoutEvent>}</li>
 *   <li><b>巢狀泛型外殼</b>：如 {@code extends BaseEventListener<DelayTaskEnvelope<OrderTimeoutEvent>>}
 *       （透過 {@link ResolvableType} 完整保留巢狀泛型結構並交由 Jackson 3 反序列化）</li>
 *   <li><b>零類別耦合反序列化</b>：實作 {@link MessageListener} 直接接收原始 AMQP {@link Message} 位元組並以 Jackson 3 轉型，
 *       徹底擺脫 {@code __TypeId__} 跨服務類別路徑耦合問題。</li>
 *   <li><b>全鏈路追蹤與冪等擴充點</b>：優先讀取 AMQP Header {@value TraceConstants#TRACE_ID_HEADER}
 *       （若為 {@link DelayTaskEnvelope} 且無標頭則退避讀取 {@code envelope.getTraceId()}），
 *       並預留 {@link #isDuplicate(BaseEvent)} 與 {@link #markProcessed(BaseEvent)} 供下游整合去重。</li>
 * </ul>
 * </p>
 *
 * @param <E> 實作 {@link BaseEvent} 的業務事件型別（或 {@link DelayTaskEnvelope}）
 * @author blcpgt
 * @since 1.0.0
 */
public abstract class BaseEventListener<E extends BaseEvent> implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(BaseEventListener.class);

    private final ObjectMapper objectMapper;
    private final JavaType eventJavaType;

    /**
     * 自動解析泛型 {@code E} 建構子（支援一般 {@link BaseEvent} 與巢狀泛型 {@link DelayTaskEnvelope}）
     *
     * @param objectMapper Jackson 3 {@link ObjectMapper}
     */
    protected BaseEventListener(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper 不得為 null");
        ResolvableType resolvedGeneric = ResolvableType.forClass(getClass())
                .as(BaseEventListener.class)
                .getGeneric(0);
        Class<?> rawClass = resolvedGeneric.resolve();
        if (rawClass == null || !BaseEvent.class.isAssignableFrom(rawClass)) {
            throw new IllegalStateException("無法解析事件型別 E，請指定 eventClass 或 JavaType: " + getClass().getName());
        }
        Type exactType = resolvedGeneric.getType();
        this.eventJavaType = this.objectMapper.getTypeFactory().constructType(exactType);
    }

    /**
     * 顯式指定事件型別建構子（適用於匿名內部類或動態代理無法推斷泛型時）
     *
     * @param objectMapper Jackson 3 {@link ObjectMapper}
     * @param eventClass   目標事件型別
     */
    protected BaseEventListener(ObjectMapper objectMapper, Class<E> eventClass) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper 不得為 null");
        Objects.requireNonNull(eventClass, "eventClass 不得為 null");
        this.eventJavaType = this.objectMapper.getTypeFactory().constructType(eventClass);
    }

    /**
     * 指定監聽之目標 RabbitMQ 佇列名稱（由 {@code RabbitSdkAutoConfiguration} 透過 {@code RabbitListenerConfigurer} 自動綁定）
     *
     * @return 目標 RabbitMQ Queue 名稱
     */
    public abstract String getQueue();

    /**
     * 指定 Listener 容器唯一識別碼（預設採去代理後的子類簡名，避免同應用多個子類 ID 衝突）
     *
     * @return 唯一 Listener ID
     */
    public String getListenerId() {
        return ClassUtils.getUserClass(getClass()).getSimpleName();
    }

    /**
     * RabbitMQ 訊息監聽入口（實作 {@link MessageListener}，由 {@code RabbitListenerConfigurer} 自動掛載）：
     * 直接萃取原始 AMQP 訊息位元組與 {@code X-Trace-Id} 標頭，委派予 {@link #process(String, String)} 執行全流程。
     *
     * @param message 原始 Spring AMQP 訊息物件
     */
    @Override
    public void onMessage(Message message) {
        Objects.requireNonNull(message, "AMQP 訊息 (Message) 不得為 null");
        byte[] body = message.getBody();
        String rawJson = body != null ? new String(body, StandardCharsets.UTF_8) : "";
        String traceIdHeader = extractTraceIdHeader(message.getMessageProperties());
        process(rawJson, traceIdHeader);
    }

    /**
     * Template Method 入口（無外部 Header 時由外殼自行退避解析 traceId）
     *
     * @param rawJson 原始事件 JSON 字串
     */
    public final void process(String rawJson) {
        process(rawJson, null);
    }

    /**
     * Template Method 核心骨架：反序列化 -> MDC 還原 -> 冪等檢查 -> 業務處理 -> 冪等標記 -> MDC 清理
     *
     * @param rawJson       原始事件 JSON 字串
     * @param traceIdHeader 來自 AMQP 標頭之追蹤碼（可為 {@code null}）
     */
    public final void process(String rawJson, String traceIdHeader) {
        E event = deserialize(rawJson);
        String traceId = resolveTraceId(traceIdHeader, event);

        boolean mdcInjected = traceId != null && !traceId.isBlank();
        if (mdcInjected) {
            MDC.put(TraceConstants.MDC_TRACE_ID_KEY, traceId);
        }
        try {
            if (isDuplicate(event)) {
                log.info("[RabbitEventListener] 略過重複事件: Queue=[{}], EventType=[{}], TraceId=[{}]",
                        getQueue(), event.getClass().getSimpleName(), traceId);
                return;
            }
            handle(event);
            markProcessed(event);
        } finally {
            if (mdcInjected) {
                MDC.remove(TraceConstants.MDC_TRACE_ID_KEY);
            }
        }
    }

    /**
     * 將原始 JSON 字串透過 Jackson 3 反序列化為強型別事件 {@code E}
     *
     * @param rawJson 原始 JSON 字串
     * @return 反序列化後之事件實例
     */
    protected E deserialize(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new IllegalArgumentException("RabbitMQ 事件 JSON 不得為空");
        }
        try {
            E event = objectMapper.readValue(rawJson, eventJavaType);
            if (event == null) {
                throw new IllegalArgumentException("RabbitMQ 事件 JSON 反序列化結果為 null");
            }
            return event;
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("RabbitMQ 事件 JSON 反序列化失敗: " + ex.getMessage(), ex);
        }
    }

    /**
     * 冪等前置檢查（預設 {@code false}；回傳 {@code true} 則略過 {@link #handle(BaseEvent)}）
     *
     * @param event 已反序列化之事件物件
     * @return 是否為重複消費事件
     */
    protected boolean isDuplicate(E event) {
        return false;
    }

    /**
     * 核心業務處理邏輯（子類必須實作）
     *
     * @param event 已反序列化之強型別事件物件
     */
    protected abstract void handle(E event);

    /**
     * 冪等完成標記（僅於 {@link #handle(BaseEvent)} 成功執行後觸發，異常時不執行）
     *
     * @param event 已成功處理之事件物件
     */
    protected void markProcessed(E event) {
    }

    private String extractTraceIdHeader(MessageProperties properties) {
        if (properties == null) {
            return null;
        }
        Object headerVal = properties.getHeader(RabbitDelayPublisher.TRACE_HEADER);
        if (headerVal instanceof byte[] bytes) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return headerVal != null ? headerVal.toString() : null;
    }

    private String resolveTraceId(String traceIdHeader, E event) {
        if (traceIdHeader != null && !traceIdHeader.isBlank()) {
            return traceIdHeader;
        }
        if (event instanceof DelayTaskEnvelope<?> envelope
                && envelope.getTraceId() != null
                && !envelope.getTraceId().isBlank()) {
            return envelope.getTraceId();
        }
        return null;
    }
}
