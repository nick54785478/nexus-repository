# `blcpgt-infra-starter-redis` 架構與規格設計手冊 (路線 B：Redisson 4.x 一步到位)

> **文件狀態**：已實作落地並通過 18 項單元測試  
> **模組座標**：`com.blcpgt.sdk:blcpgt-infra-starter-redis:1.0.0-SNAPSHOT`  
> **技術基準**：Java 21 ｜ Spring Boot 4.2.0 ｜ Redisson 4.3.1 (`redisson-spring-boot-starter`) ｜ Spring Data Redis (`StringRedisTemplate`) ｜ Jackson 3 (`tools.jackson`)  
> **架構範本**：精簡六角形 SDK 範本（`application/port` / `application/exception` / `infra/adapter` / `config`）  
> **延伸閱讀**：下游微服務快速接入請參閱 [blcpgt-infra-starter-redis-配置與使用手冊.md](./blcpgt-infra-starter-redis-配置與使用手冊.md)。

---

## 一、模組定位與架構邊界紅線

`blcpgt-infra-starter-redis` 採用 **路線 B（一步到位，以 Redisson 4.x 分散式鎖與限流為主力，結合 `StringRedisTemplate` + Jackson 3 純 JSON 快取）**，按**業務能力場景**而非 Redis 資料結構切分 4 個高內聚 Port。

### 1. 嚴格模組邊界規範（除 `blcpgt-infra-core` 外，零其餘子模組耦合）

| 依賴對象 | 依賴狀態 | 邊界說明 |
| :--- | :---: | :--- |
| **`blcpgt-infra-core`** | **允許（唯一內部依賴）** | 100% Pure Java，僅用於讓 `LockAcquisitionException`、`RateLimitExceededException` 繼承 `BaseException` 與使用 `CommonErrorCode`。 |
| **`blcpgt-infra-starter-jpa`** | **嚴格禁止** | 零資料庫／Hibernate 依賴。 |
| **`blcpgt-infra-starter-kafka`** | **嚴格禁止** | 零 Kafka 依賴；消費端冪等由下游微服務自行將 `IdempotencyStore` 注入 `BaseEventHandler` 子類組合。 |
| **`blcpgt-infra-starter-rabbitmq`** | **嚴格禁止** | 零 RabbitMQ 依賴；消費端冪等由下游微服務自行將 `IdempotencyStore` 注入 `BaseEventListener` 子類組合。 |
| **`blcpgt-infra-starter-id`** | **嚴格禁止** | 零發號模組依賴。 |
| **`blcpgt-infra-starter-web`** | **嚴格禁止** | 零 Servlet / Web MVC 依賴（純 Worker / Batch 服務亦可安心引入）。 |

> **零耦合協作原則**：若下游微服務同時使用 `starter-kafka`（或 `starter-rabbitmq`）與 `starter-redis`，兩個 SDK 彼此完全不知情，由**下游微服務**在自己的 Consumer 子類中注入 `IdempotencyStore` 覆寫 `isDuplicate()` / `markProcessed()` 完成整合。

### 2. SDK 與下游微服務的責任邊界

| 維度 | `blcpgt-infra-starter-redis` 職責 | 下游微服務職責 |
| :--- | :--- | :--- |
| **Redis 連線與拓撲** | 僅提供 `blcpgt.redis.*` 行為開關、前綴與預設超時設定。 | 全權配置 `spring.data.redis.*`（Host、Port、Password、Database、Cluster / Sentinel / SSL）。 |
| **序列化規範** | 快取層強制以 `StringRedisTemplate` + 單例 Jackson 3 `ObjectMapper` 讀寫純 UTF-8 JSON（零 `@class` 類別耦合）。 | 僅需傳遞一般 Java 物件或 Record，無須實作 `Serializable` 或加 Jackson 註解。 |
| **分散式鎖與限流** | 透過 `RedissonClient` 封裝 Watchdog 自動續期、Pub/Sub 等待鎖、可重入／公平鎖與令牌桶限流。 | 呼叫 `DistributedLockOperator.executeWithLock(...)` 或 `RateLimiter.tryAcquire(...)`；遇客製需求可自訂 Bean 覆蓋。 |
| **特殊資料結構** | **不包皮** `ZSet` 排行榜、`Geo`、`HyperLogLog`、`Bitmap`。 | 特殊場景直接注入 Spring 原生 `StringRedisTemplate` 或 `RedissonClient` 操作。 |

---

## 二、預期 Maven 依賴清單 (`pom.xml`)

- `com.blcpgt.sdk:blcpgt-infra-core`（純 Java 異常基底）
- `org.redisson:redisson-spring-boot-starter`（4.x 版本，於父工程 `blcpgt-infra-sdk/pom.xml` `<properties>` 集中管控；自動對齊 Spring Boot 4.x `redisson-spring-data-4x` 並同時提供 `RedissonClient` 與 `StringRedisTemplate`）
- `org.springframework.boot:spring-boot-starter-jackson`（Spring Boot 4.2 統一管理，提供單例 Jackson 3 `ObjectMapper`）
- `org.projectlombok:lombok`（`<optional>true</optional>`，不傳遞污染下游）

---

## 三、精簡六角形內部結構規劃

```text
blcpgt-infra-starter-redis/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/blcpgt/sdk/redis/
    │   │   ├── application/
    │   │   │   ├── port/                                   # 【對外 4 大業務能力 Port】
    │   │   │   │   ├── DistributedLockOperator.java        # 主力：分散式互斥鎖操作器 (Watchdog / 公平鎖 / 模板方法)
    │   │   │   │   ├── CacheOperator.java                  # 快取讀寫 + Cache-Aside + 防穿透/防雪崩/防擊穿
    │   │   │   │   ├── IdempotencyStore.java               # 冪等防重 (對接 MQ Consumer 與 API 防重)
    │   │   │   │   └── RateLimiter.java                    # 分散式令牌桶限流
    │   │   │   └── exception/                              # 【標準業務例外 (繼承 core.BaseException)】
    │   │   │       ├── LockAcquisitionException.java       # 搶鎖超時或中斷異常
    │   │   │       └── RateLimitExceededException.java     # 觸發限流保護異常
    │   │   ├── infra/
    │   │   │   ├── support/                                # 【基礎設施支撐元件】
    │   │   │   │   └── RedisKeyPrefixResolver.java         # 統一 Key 命名空間前綴解析 (<app>:<category>:<key>)
    │   │   │   └── adapter/                                # 【基礎設施適配實作層】
    │   │   │       ├── RedissonDistributedLockOperatorImpl.java # 封裝 RedissonClient RLock (Watchdog + isHeldByCurrentThread)
    │   │   │       ├── RedissonRateLimiterImpl.java        # 封裝 RedissonClient RRateLimiter
    │   │   │       ├── RedisCacheOperatorImpl.java         # StringRedisTemplate + Jackson 3 + TTL Jitter + Single-Flight
    │   │   │       └── RedisIdempotencyStoreImpl.java      # StringRedisTemplate SET NX EX + 失敗釋放
    │   │   └── config/                                     # 【自動裝配層】
    │   │       ├── RedisSdkProperties.java                 # @ConfigurationProperties(prefix = "blcpgt.redis")
    │   │       └── RedisSdkAutoConfiguration.java          # 條件式自動裝配與 @ConditionalOnMissingBean
    │   └── resources/META-INF/spring/
    │       └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
    └── test/java/com/blcpgt/sdk/redis/                     # 【單元測試與自動裝配測試】
        ├── infra/
        │   ├── support/
        │   │   └── RedisKeyPrefixResolverTest.java
        │   └── adapter/
        │       ├── RedissonDistributedLockOperatorImplTest.java
        │       ├── RedissonRateLimiterImplTest.java
        │       ├── RedisCacheOperatorImplTest.java
        │       └── RedisIdempotencyStoreImplTest.java
        └── config/
            ├── RedisSdkAutoConfigurationTest.java
            └── RedisSdkPropertiesTest.java
```

### 內部元件依賴關係圖

```mermaid
flowchart LR
    subgraph Core ["blcpgt-infra-core 唯一內部依賴"]
        BaseEx["BaseException / CommonErrorCode"]
    end

    subgraph RedisStarter ["blcpgt-infra-starter-redis 精簡六角形結構"]
        subgraph AppLayer ["application 應用契約層"]
            LockPort["port.DistributedLockOperator"]
            CachePort["port.CacheOperator"]
            IdemPort["port.IdempotencyStore"]
            RatePort["port.RateLimiter"]
            Ex["exception.LockAcquisitionException<br/>RateLimitExceededException"]
        end

        subgraph InfraLayer ["infra 適配實作層"]
            Prefix["RedisKeyPrefixResolver<br/>命名空間隔離前綴"]
            LockImpl["RedissonDistributedLockOperatorImpl<br/>RedissonClient RLock + Watchdog"]
            RateImpl["RedissonRateLimiterImpl<br/>RedissonClient RRateLimiter"]
            CacheImpl["RedisCacheOperatorImpl<br/>StringRedisTemplate + Jackson 3"]
            IdemImpl["RedisIdempotencyStoreImpl<br/>StringRedisTemplate SET NX EX"]
        end

        subgraph ConfigLayer ["config 自動裝配層"]
            AutoCfg["RedisSdkAutoConfiguration"]
            Props["RedisSdkProperties"]
        end
    end

    Ex -.->|"extends"| BaseEx
    LockImpl -.->|"implements"| LockPort
    RateImpl -.->|"implements"| RatePort
    CacheImpl -.->|"implements"| CachePort
    IdemImpl -.->|"implements"| IdemPort
    LockImpl & RateImpl & CacheImpl & IdemImpl --> Prefix
    CacheImpl -.->|"熱點防擊穿可選協同"| LockPort
    AutoCfg --> Props
    AutoCfg -.-> LockImpl & RateImpl & CacheImpl & IdemImpl
```

---

## 四、四大 Port 核心契約與實作細節設計

### 1. `DistributedLockOperator`（主力：基於 Redisson `RLock`）
```java
public interface DistributedLockOperator {

    /**
     * 以 Watchdog 自動續期模式執行受鎖保護的業務邏輯（最推薦：業務未結束前自動續期，絕不提前釋放）
     */
    <T> T executeWithLock(String lockKey, Duration waitTime, Supplier<T> action);

    /**
     * 以顯式固定租約時間執行受鎖保護的業務邏輯（到期自動釋放，不啟用 Watchdog）
     */
    <T> T executeWithLock(String lockKey, Duration waitTime, Duration leaseTime, Supplier<T> action);

    /**
     * 無回傳值重載（Watchdog 模式）
     */
    default void executeWithLock(String lockKey, Duration waitTime, Runnable action) {
        executeWithLock(lockKey, waitTime, () -> { action.run(); return null; });
    }

    /**
     * 公平鎖模式（嚴格依先到先得順序取得鎖，適用於排隊扣庫存／抽籤場景）
     */
    <T> T executeWithFairLock(String lockKey, Duration waitTime, Supplier<T> action);
}
```
- **安全解鎖紅線**：`finally` 中一律先檢查 `if (lock.isLocked() && lock.isHeldByCurrentThread()) { lock.unlock(); }`，徹底避免鎖已過期或非本執行緒持有時拋出 `IllegalMonitorStateException` 或誤刪他人鎖。
- **Watchdog 機制**：呼叫 `lock.tryLock(waitTime.toMillis(), -1L, TimeUnit.MILLISECONDS)`（`leaseTime = -1`）時，Redisson 預設鎖 30 秒並每 10 秒自動續期，直到 `unlock()` 或 JVM 崩潰超時自動釋放。

### 2. `CacheOperator`（純 JSON 快取：基於 `StringRedisTemplate` + Jackson 3）
```java
public interface CacheOperator {

    void set(String key, Object value, Duration ttl);

    <T> Optional<T> get(String key, Class<T> type);

    <T> Optional<T> get(String key, TypeReference<T> typeRef);

    /**
     * Cache-Aside 旁路模式（快取命中直接回傳；未命中執行 loader 載入並自動回填快取）
     */
    <T> T getOrLoad(String key, Class<T> type, Duration ttl, Supplier<T> loader);

    /**
     * 防熱點 Key 擊穿版 Cache-Aside（未命中時透過 DistributedLockOperator 單飛互斥 + Double-Check 載入回填）
     */
    <T> T getOrLoadWithLock(String key, Class<T> type, Duration ttl, Duration lockWaitTime, Supplier<T> loader);

    boolean delete(String key);

    long delete(Collection<String> keys);

    boolean exists(String key);

    boolean expire(String key, Duration ttl);

    long increment(String key, long delta, Duration ttlIfAbsent);
}
```
- **防快取雪崩（TTL Jitter）**：當 `blcpgt.redis.cache.ttl-jitter-percent > 0`（預設 `10`%）時，寫入 TTL 自動加上 `0% ~ +10%` 隨機抖動，避免整批熱點快取在同一毫秒同時失效打穿資料庫。
- **防快取穿透（Null Placeholder）**：當 `blcpgt.redis.cache.cache-null-values=true` 時，若 `loader` 回傳 `null`，寫入短 TTL 特殊空值標記（如 `__NULL__`，預設 30 秒），擋掉惡意查詢不存在 ID 的資料庫穿透攻擊。

### 3. `IdempotencyStore`（冪等去重：基於 `StringRedisTemplate`）
```java
public interface IdempotencyStore {

    /**
     * 原子搶佔冪等鍵（SET NX EX）：首次進入回傳 true；重複請求回傳 false
     */
    boolean tryAcquire(String idempotencyKey, Duration ttl);

    /**
     * 查詢冪等鍵是否已存在
     */
    boolean exists(String idempotencyKey);

    /**
     * 主動釋放冪等鍵（用於業務處理拋錯且希望允許上游或 MQ 重試的場景）
     */
    void release(String idempotencyKey);
}
```

### 4. `RateLimiter`（分散式令牌桶限流：基於 Redisson `RRateLimiter`）
```java
public interface RateLimiter {

    /**
     * 嘗試在指定時間視窗內取得 1 枚令牌（原子限流判定）
     */
    boolean tryAcquire(String key, long maxPermits, Duration window);

    /**
     * 受限流保護之執行模板（超限自動拋出 RateLimitExceededException，可由 starter-web GlobalExceptionHandler 攔截）
     */
    <T> T executeWithRateLimit(String key, long maxPermits, Duration window, Supplier<T> action);
}
```

---

## 五、熱點快取防擊穿 (`getOrLoadWithLock`) 執行時序

```mermaid
sequenceDiagram
    autonumber
    participant Biz as 業務查詢服務
    participant Cache as RedisCacheOperatorImpl
    participant Lock as RedissonDistributedLockOperatorImpl
    participant Redis as Redis Server
    participant DB as RDBMS

    Biz->>Cache: getOrLoadWithLock("product:1001", ProductDto.class, 10m, 3s, loader)
    Cache->>Redis: GET "order-service:cache:product:1001"
    alt 首次命中快取
        Redis-->>Cache: JSON 字串 (或 __NULL__)
        Cache-->>Biz: Jackson 3 反序列化回傳
    else 快取未命中 (Cache Miss)
        Cache->>Lock: executeWithLock("cache-load:product:1001", 3s, ...)
        Note over Lock: Redisson RLock Pub/Sub 等待並自動 Watchdog 續期
        Lock->>Cache: 進入臨界區 -> Double-Check 再讀一次快取
        Cache->>Redis: GET "order-service:cache:product:1001"
        alt 前一執行緒已回填
            Redis-->>Cache: JSON 字串
            Cache-->>Biz: 直接回傳 (避免重複查 DB)
        else 確認仍未命中 (單飛載入)
            Cache->>DB: loader.get() 查詢資料庫
            DB-->>Cache: 回傳結果 (或 null)
            Cache->>Redis: SETEX "order-service:cache:product:1001" (TTL + 隨機 Jitter)
            Note over Lock: finally 安全 unlock()
            Cache-->>Biz: 回傳結果
        end
    end
```

---

## 六、外部化配置規格 (`blcpgt.redis.*`)

```yaml
# 下游微服務自行配置 Redis 連線
spring:
  application:
    name: order-service
  data:
    redis:
      host: ${REDIS_HOST:localhost}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASS:}
      database: 0

# Redis SDK 外部化配置（以下皆為預設值）
blcpgt:
  redis:
    enabled: true
    key-prefix: ${spring.application.name:app}  # 全域命名空間前綴，避免跨微服務撞 Key
    cache:
      enabled: true
      default-ttl: 10m                          # 預設快取過期時間
      ttl-jitter-percent: 10                    # 隨機過期抖動百分比 (0~50，0 代表停用)
      cache-null-values: true                   # 是否啟用空值短快取防穿透
      null-value-ttl: 30s                       # 空值快取存活時間
    lock:
      enabled: true
      default-wait-time: 3s                     # 預設搶鎖等待時間
      watchdog-timeout: 30s                     # Redisson Watchdog 預設鎖租約時長
    idempotency:
      enabled: true
      default-ttl: 24h                          # 預設冪等鍵保留時長
    rate-limiter:
      enabled: true
```

---

## 七、關鍵架構設計決策 (ADR)

### ADR-01：快取與冪等走 `StringRedisTemplate` + Jackson 3，鎖與限流走 `RedissonClient`
- **原因**：Redisson 預設二進位編解碼器可讀性差且易產生類別耦合；將「資料儲存（純 UTF-8 JSON）」交給 `StringRedisTemplate` + 單例 Jackson 3 `ObjectMapper`，將「分散式協調原語（Watchdog 鎖 / Pub-Sub / 令牌桶）」交給 `RedissonClient`，兩者共用同一份 `spring.data.redis.*` 連線設定，各取所長。

### ADR-02：嚴格禁止跨 Starter 依賴，透過下游組合實現 MQ 冪等
- **原因**：若在 `starter-kafka` 或 `starter-rabbitmq` 直接引入 `starter-redis`，會迫使不需要 Redis 的微服務背上 Redisson 全家桶。透過保持「除 `core` 外零互依」紅線，微服務只在需要 Redis 冪等時同時引入兩者並於 Consumer 注入 `IdempotencyStore` 即可。

### ADR-03：統一 Key 命名空間前綴隔離 (`<keyPrefix>:<category>:<key>`)
- **原因**：中小型架構常由多個微服務共用同一個 Redis 實例；強制按 `key-prefix` 與功能類別（`cache` / `lock` / `idem` / `ratelimit`）分層命名，既防止衝突又方便維運於 Redis Insight 依前綴檢視與批量清理。

---

## 八、單元測試涵蓋矩陣（共 18 項測試）

| 測試類別 | 測試數 | 驗證重點 |
| :--- | :---: | :--- |
| [RedisKeyPrefixResolverTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-redis/src/test/java/com/blcpgt/sdk/redis/infra/support/RedisKeyPrefixResolverTest.java) | 2 | 前綴正規化、去重冒號、4 種功能分類前綴組裝與空白鍵名快速失敗。 |
| [RedissonDistributedLockOperatorImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-redis/src/test/java/com/blcpgt/sdk/redis/infra/adapter/RedissonDistributedLockOperatorImplTest.java) | 4 | Watchdog 模式 (`leaseTime = -1`)、顯式租約模式、公平鎖、搶鎖失敗拋 `LockAcquisitionException`、`finally` 僅於 `isHeldByCurrentThread()` 時解鎖。 |
| [RedisCacheOperatorImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-redis/src/test/java/com/blcpgt/sdk/redis/infra/adapter/RedisCacheOperatorImplTest.java) | 4 | Jackson 3 泛型 (`Class` / `TypeReference`) 序列化反序列化、TTL Jitter 範圍、空值佔位防穿透、`getOrLoad` 與 `getOrLoadWithLock` Double-Check 單飛、首次 `increment` 自動過期驗證。 |
| [RedisIdempotencyStoreImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-redis/src/test/java/com/blcpgt/sdk/redis/infra/adapter/RedisIdempotencyStoreImplTest.java) | 2 | `tryAcquire` 首次成功／重複回傳 `false`、`exists` 查詢、`release` 異常釋放重試。 |
| [RedissonRateLimiterImplTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-redis/src/test/java/com/blcpgt/sdk/redis/infra/adapter/RedissonRateLimiterImplTest.java) | 2 | 令牌桶放行、超限拋出 `RateLimitExceededException` (429) 與非法參數檢核。 |
| [RedisSdkAutoConfigurationTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-redis/src/test/java/com/blcpgt/sdk/redis/config/RedisSdkAutoConfigurationTest.java) | 3 | 預設 4 大 Port 全自動裝配與 Watchdog Customizer 套用、子開關獨立停用、`blcpgt.redis.enabled=false` 停用。 |
| [RedisSdkPropertiesTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-redis/src/test/java/com/blcpgt/sdk/redis/config/RedisSdkPropertiesTest.java) | 1 | `blcpgt.redis.*` 預設值完整性驗證。 |
