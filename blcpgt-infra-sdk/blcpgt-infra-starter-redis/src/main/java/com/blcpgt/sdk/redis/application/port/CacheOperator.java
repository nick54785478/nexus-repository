package com.blcpgt.sdk.redis.application.port;

import tools.jackson.core.type.TypeReference;

import java.time.Duration;
import java.util.Collection;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Redis 快取操作介面 (Public SDK Port — 純 UTF-8 JSON + 防雪崩 / 防穿透 / 防擊穿)
 * <p>
 * <b>【架構定位】</b><br>
 * 聚焦微服務 80% 高頻快取場景，底層採 {@code StringRedisTemplate} + 單例 Jackson 3 {@code ObjectMapper}
 * 儲存純淨 JSON 字串（零 {@code @class} 類別路徑耦合），並自動加上微服務命名空間前綴、隨機 TTL 抖動與 Cache-Aside 載入模式。
 * </p>
 *
 * @author blcpgt
 * @since 1.0.0
 */
public interface CacheOperator {

    /**
     * 寫入快取物件並指定過期時間（自動套用命名空間前綴與可選隨機 TTL 抖動防雪崩）
     *
     * @param key   業務邏輯鍵名
     * @param value 快取值物件（不可為 {@code null}）
     * @param ttl   過期時間（為 {@code null} 時採用預設 {@code blcpgt.redis.cache.default-ttl}）
     */
    void set(String key, Object value, Duration ttl);

    /**
     * 依指定型別讀取並反序列化快取物件
     *
     * @param key  業務邏輯鍵名
     * @param type 目標反序列化型別
     * @param <T>  回傳型別
     * @return 快取命中且非空值佔位時回傳 {@link Optional} 包裝結果，否則回傳 {@link Optional#empty()}
     */
    <T> Optional<T> get(String key, Class<T> type);

    /**
     * 依複雜泛型 {@link TypeReference}（如 {@code List<OrderDto>}）讀取並反序列化快取物件
     *
     * @param key     業務邏輯鍵名
     * @param typeRef Jackson 3 泛型參考型別
     * @param <T>     回傳型別
     * @return 快取命中結果，未命中或為空值佔位時回傳 {@link Optional#empty()}
     */
    <T> Optional<T> get(String key, TypeReference<T> typeRef);

    /**
     * Cache-Aside 旁路模式：命中直接回傳；未命中時呼叫 {@code loader} 載入並自動回填快取
     * <p>
     * 當 {@code blcpgt.redis.cache.cache-null-values=true} 且 {@code loader} 回傳 {@code null} 時，
     * 會自動寫入短 TTL 空值佔位符以防快取穿透。
     * </p>
     *
     * @param key    業務邏輯鍵名
     * @param type   目標型別
     * @param ttl    快取過期時間
     * @param loader 快取未命中時之資料來源載入器
     * @param <T>    資料型別
     * @return 快取或資料來源載入結果（可能為 {@code null}）
     */
    <T> T getOrLoad(String key, Class<T> type, Duration ttl, Supplier<T> loader);

    /**
     * 防熱點 Key 擊穿版 Cache-Aside：未命中時透過 {@link DistributedLockOperator} 單飛互斥 + Double-Check 載入回填
     *
     * @param key          業務邏輯鍵名
     * @param type         目標型別
     * @param ttl          快取過期時間
     * @param lockWaitTime 搶鎖最長等待時間
     * @param loader       資料來源載入器
     * @param <T>          資料型別
     * @return 快取或單飛載入結果（可能為 {@code null}）
     */
    <T> T getOrLoadWithLock(String key, Class<T> type, Duration ttl, Duration lockWaitTime, Supplier<T> loader);

    /**
     * 刪除單一快取鍵
     *
     * @param key 業務邏輯鍵名
     * @return 是否成功刪除
     */
    boolean delete(String key);

    /**
     * 批次刪除多個快取鍵
     *
     * @param keys 業務邏輯鍵名集合
     * @return 實際刪除筆數
     */
    long delete(Collection<String> keys);

    /**
     * 檢查快取鍵是否存在
     *
     * @param key 業務邏輯鍵名
     * @return 是否存在
     */
    boolean exists(String key);

    /**
     * 重設既有快取鍵之過期時間
     *
     * @param key 業務邏輯鍵名
     * @param ttl 新的過期時間
     * @return 是否設定成功
     */
    boolean expire(String key, Duration ttl);

    /**
     * 原子遞增計數器（若鍵首次建立且 {@code ttlIfAbsent} 非空則自動設定過期時間）
     *
     * @param key         業務邏輯鍵名
     * @param delta       遞增量（可為正或負）
     * @param ttlIfAbsent 首次建立計數器時設定之過期時間（可為 {@code null}）
     * @return 遞增後的最新數值
     */
    long increment(String key, long delta, Duration ttlIfAbsent);
}
