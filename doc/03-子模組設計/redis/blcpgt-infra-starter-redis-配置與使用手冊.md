# `blcpgt-infra-starter-redis` 配置與使用手冊 (Quick Start & User Guide)

> **適用對象**：引入 `blcpgt-infra-starter-redis` 的下游業務微服務開發者  
> **環境需求**：Java 21 ｜ Spring Boot 4.2.0 ｜ Redis 6/7  
> **延伸閱讀**：若需了解四大 Port 設計原理、嚴格邊界紅線（零跨切片耦合）、單飛時序圖與 18 項測試矩陣，請參閱 [blcpgt-infra-starter-redis-架構與規格設計手冊.md](./blcpgt-infra-starter-redis-架構與規格設計手冊.md)。

---

## Step 1：引入 Maven 依賴 (`pom.xml`)

透過 `blcpgt-infra-bom` 統一鎖定版本後，只需引入 `blcpgt-infra-starter-redis`（自動帶入 Redisson 4.3.1、`StringRedisTemplate`、Jackson 3 與純 Java `blcpgt-infra-core`）：

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.blcpgt.sdk</groupId>
            <artifactId>blcpgt-infra-bom</artifactId>
            <version>1.0.0-SNAPSHOT</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-redis</artifactId>
    </dependency>
</dependencies>
```

---

## Step 2：配置 `application.yml`

下游微服務自行配置 `spring.data.redis.*` 連線位址；`blcpgt.redis.*` 皆有合理預設值，可按需微調：

```yaml
spring:
  application:
    name: order-service
  data:
    redis:
      host: ${REDIS_HOST:localhost}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASS:}
      database: 0

blcpgt:
  redis:
    enabled: true
    key-prefix: ${spring.application.name:app}  # 自動產生 <prefix>:{cache|lock|idem|ratelimit}:<key>
    cache:
      enabled: true
      default-ttl: 10m
      ttl-jitter-percent: 10   # 隨機增加 0%~+10% TTL 防快取雪崩
      cache-null-values: true  # 寫入短時效空值佔位防穿透
      null-value-ttl: 30s
    lock:
      enabled: true
      default-wait-time: 3s
      watchdog-timeout: 30s    # Redisson Watchdog 自動續期基準超時 (每 10s 續期回 30s)
    idempotency:
      enabled: true
      default-ttl: 24h
    rate-limiter:
      enabled: true
```

---

## Step 3：分散式互斥鎖 (`DistributedLockOperator`)

```java
@Service
public class InventoryService {

    private final DistributedLockOperator distributedLockOperator;

    public InventoryService(DistributedLockOperator distributedLockOperator) {
        this.distributedLockOperator = distributedLockOperator;
    }

    /**
     * 1. Watchdog 自動續期模式（不傳 leaseTime，最推薦）：長耗時核心業務絕不提前釋放鎖
     */
    public void deductStock(Long skuId, int qty) {
        distributedLockOperator.executeWithLock("stock:" + skuId, Duration.ofSeconds(3), () -> {
            // 查詢並扣減庫存，執行完畢自動安全解鎖
        });
    }

    /**
     * 2. 顯式固定租約模式（傳入 leaseTime，關閉 Watchdog）：適合防外部呼叫卡死之定時任務
     */
    public void runDailySync() {
        distributedLockOperator.executeWithLock("job:daily-sync", Duration.ofSeconds(1), Duration.ofMinutes(5), () -> {
            // 最多鎖定 5 分鐘自動退場
        });
    }

    /**
     * 3. 公平鎖模式（嚴格先到先得 + Watchdog 續期）
     */
    public String drawCoupon(Long campaignId) {
        return distributedLockOperator.executeWithFairLock("coupon:" + campaignId, Duration.ofSeconds(2), () -> "COUPON-01");
    }
}
```

---

## Step 4：純 JSON 快取操作 (`CacheOperator`)

```java
@Service
public class ProductQueryService {

    private final CacheOperator cacheOperator;
    private final ProductRepository productRepository;

    public ProductQueryService(CacheOperator cacheOperator, ProductRepository productRepository) {
        this.cacheOperator = cacheOperator;
        this.productRepository = productRepository;
    }

    /**
     * 1. 熱點商品防擊穿查詢（未命中時自動單飛加鎖 + Double-Check + 空值防穿透 + TTL Jitter）
     */
    public ProductDto getHotProduct(Long productId) {
        return cacheOperator.getOrLoadWithLock(
                "product:" + productId,
                ProductDto.class,
                Duration.ofMinutes(15),
                Duration.ofSeconds(2),
                () -> productRepository.findDtoById(productId).orElse(null)
        );
    }

    /**
     * 2. 泛型清單讀取（TypeReference）
     */
    public List<ProductDto> getHotList() {
        return cacheOperator.get("products:hot", new TypeReference<List<ProductDto>>() {})
                .orElseGet(List::of);
    }
}
```

---

## Step 5：冪等防重 (`IdempotencyStore`) — 零耦合整合 Kafka / RabbitMQ

`blcpgt-infra-starter-redis` 與 MQ 切片之間**零相互依賴**；下游微服務若需對 Kafka `BaseEventHandler` 或 RabbitMQ `BaseEventListener` 開啟 Redis 冪等去重，只需在自己的 Consumer 子類注入 `IdempotencyStore` 即可：

```java
@Component
public class OrderEventConsumer extends BaseEventHandler<OrderCreatedEvent> {

    private final IdempotencyStore idempotencyStore;

    public OrderEventConsumer(ObjectMapper objectMapper, IdempotencyStore idempotencyStore) {
        super(objectMapper);
        this.idempotencyStore = idempotencyStore;
    }

    @Override
    public String getTopic() {
        return "order-events";
    }

    @Override
    protected boolean isDuplicate(EventMessage<OrderCreatedEvent> message) {
        // 首次 tryAcquire=true 表示非重複；重複時回傳 true 略過 handle()
        return !idempotencyStore.tryAcquire("kafka:" + message.eventId(), Duration.ofHours(24));
    }

    @Override
    protected void handle(EventMessage<OrderCreatedEvent> message) {
        try {
            // 核心業務處理
        } catch (RuntimeException ex) {
            // 若異常需要讓 Kafka/RabbitMQ 重試，主動釋放冪等鍵
            idempotencyStore.release("kafka:" + message.eventId());
            throw ex;
        }
    }
}
```

---

## Step 6：分散式令牌桶限流 (`RateLimiter`)

```java
@Service
public class SmsService {

    private final RateLimiter rateLimiter;

    public SmsService(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    /**
     * 同一手機號每分鐘最多發送 1 次簡訊；超限自動拋出 RateLimitExceededException (429)
     */
    public void sendVerifyCode(String phone) {
        rateLimiter.executeWithRateLimit("sms:" + phone, 1L, Duration.ofMinutes(1), () -> {
            // 呼叫簡訊服務商
        });
    }
}
```

---

## Step 7：常見問題與避坑指南 (FAQ)

| 常見現象 | 原因說明 | 建議解法 |
| :--- | :--- | :--- |
| **需要操作 `ZSet` 排行榜、`Geo` 或 `Bitmap`** | SDK 僅封裝高重複、高踩坑的四大業務能力，不包皮全量 Redis 指令。 | 直接注入 Spring 原生 `StringRedisTemplate` 或 `RedissonClient` 操作即可。 |
| **使用 Watchdog 鎖時，業務呼叫外部 API 沒設 Timeout** | Watchdog 會持續為存活執行緒續期，若外部請求永久 Hang 住將導致鎖無法釋放。 | 務必為所有外部 HTTP / DB 呼叫設定超時；若需硬上限強制退場，改用帶 `leaseTime` 的重載。 |
| **Redis 內看到的 Key 前面多了一段前綴** | `RedisKeyPrefixResolver` 會自動補上 `<key-prefix>:{cache\|lock\|idem\|ratelimit}:` 避免跨服務撞 Key。 | 屬預期設計，可透過 `blcpgt.redis.key-prefix` 自訂命名空間。 |
