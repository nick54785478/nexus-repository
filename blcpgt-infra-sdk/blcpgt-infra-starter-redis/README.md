# `blcpgt-infra-starter-redis`

基於 **Spring Boot 4.2.0 + Redisson 4.x + Jackson 3** 打造的 Redis 基礎設施獨立切片（除純 Java `blcpgt-infra-core` 外，與其餘所有 SDK 子模組零耦合）。

## 四大業務能力 Port
1. **`DistributedLockOperator`**（Redisson `RLock`）：內建 Watchdog 自動續期（不傳 `leaseTime`）、顯式固定租約、公平鎖與 `isHeldByCurrentThread()` 安全解鎖。
2. **`CacheOperator`**（`StringRedisTemplate` + 單例 Jackson 3）：純 UTF-8 JSON 零 `@class` 耦合、TTL Jitter 防雪崩、空值佔位防穿透、`getOrLoadWithLock` 單飛防擊穿。
3. **`IdempotencyStore`**（`SET NX EX`）：原子冪等防重與失敗主動釋放，可由下游自由組合至 HTTP API 或 MQ 消費端。
4. **`RateLimiter`**（Redisson `RRateLimiter`）：跨節點全域令牌桶限流與超限異常模板。

## 延伸閱讀
- 完整設計與規格書：[blcpgt-infra-starter-redis-架構與規格設計手冊.md](../../doc/03-子模組設計/redis/blcpgt-infra-starter-redis-架構與規格設計手冊.md)
