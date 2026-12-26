# `blcpgt-infra-sdk` 技術儲備與開發待辦清單 (Backlog)

> **文件定位**：集中追蹤 `blcpgt-infra-sdk` 後續規劃的新增獨立切片模組、跨模組架構演進與技術儲備項目。  
> **架構準則**：所有新增切片皆須遵循 [16-個人SDK架構演進設計_從Port-Adapter轉型標準Interface-Impl實踐手冊.md](./02-後續開發設計/16-個人SDK架構演進設計_從Port-Adapter轉型標準Interface-Impl實踐手冊.md) 定案的**精簡六角形 SDK 範本**（`iface` / `application/port` / `application/contract` / `infra/adapter` / `config`），統一納入 `blcpgt-infra-bom` 版本治理並接入 GitLab CI/CD 與 SonarQube 品質門禁。

---

## 一、Backlog 總覽表

| 優先級 | 儲備項目 / 模組名稱 | 預計 Maven 座標 | 技術選型與核心方向 | 狀態 |
| :---: | :--- | :--- | :--- | :---: |
| **P0** | **RabbitMQ 切片功能完備化**<br>(`blcpgt-infra-starter-rabbitmq`) | `com.blcpgt.sdk:blcpgt-infra-starter-rabbitmq` | Jackson 3 `JacksonJsonMessageConverter` 自動裝配、`RabbitMessagePublisher` 即時發布、毒丸防護（`MessageRecoverer` + 防無限 requeue）、Confirm/Returns 回呼、`DelayQueueTopology` 建構工具 | 已完成 |
| **P1** | **Redis 獨立切片（Redisson 4.x 路線 B）**<br>(`blcpgt-infra-starter-redis`) | `com.blcpgt.sdk:blcpgt-infra-starter-redis` | Redisson 4.x（`DistributedLockOperator` Watchdog 鎖 + `RateLimiter` 令牌桶）結合 `StringRedisTemplate` + Jackson 3（`CacheOperator` + `IdempotencyStore`），嚴守除 `core` 外零其餘子模組耦合 | 已完成 |
| **P2** | **通用 AMQP 1.0 獨立切片**<br>(`blcpgt-infra-starter-amqp`) | `com.blcpgt.sdk:blcpgt-infra-starter-amqp` | Spring Boot 4.2 `spring-boot-starter-amqp`（`spring-amqp-client` + `qpid-protonj2`），不限於 RabbitMQ，支援跨 Broker 通用 AMQP 1.0 介接 | 規劃中 |
| **P3** | **跨 MQ 事件契約抽離與消費冪等套件** | `blcpgt-infra-core` / 獨立冪等擴充 | 評估將無技術耦合之 `EventMessage` 與冪等介面抽離共用，並提供 Redis / DB 預設冪等去重實作 | 規劃中 |
| **P4** | **S3 協議中立物件儲存獨立切片**<br>(`blcpgt-infra-starter-s3blob`) | `com.blcpgt.sdk:blcpgt-infra-starter-s3blob` | AWS SDK v2 (`2.61.4`, `s3` + `apache5-client`) S3 協議中立引擎（AWS S3 / MinIO / RustFS / Ceph / R2 / OSS 無痛切換）、大檔自動 Multipart、內外網分離 Presigned URL | 已完成 |
| **P5** | **Excel 串流讀寫獨立切片**<br>(`blcpgt-infra-starter-excel`) | `com.blcpgt.sdk:blcpgt-infra-starter-excel` | EasyExcel / SAX 低記憶體串流匯入匯出、動態表頭與逐行校驗 SPI | 規劃中 |
| **P6** | **PDF 文件生成獨立切片**<br>(`blcpgt-infra-starter-pdf`) | `com.blcpgt.sdk:blcpgt-infra-starter-pdf` | OpenHTMLtoPDF / PDFBox、HTML 模板渲染、中文字型快取與水印／簽章後處理 SPI | 規劃中 |

---

## 二、各項儲備模組設計規劃詳述

### P0：`blcpgt-infra-starter-rabbitmq` 功能完備化（5 項核心能力）
- **實作範圍**：
  1. **Jackson 3 `JacksonJsonMessageConverter` 自動裝配**：取代 Spring Boot 4.2 已棄用的 `Jackson2JsonMessageConverter`，與 `BaseEventListener` 形成零配置 JSON 閉環。
  2. **一般即時訊息發布 Port (`RabbitMessagePublisher`)**：支援 `publish(exchange, routingKey, BaseEvent)` 與 `publishToQueue(queue, BaseEvent)`，同步提供 AMQP 0.9.1 與 AMQP 1.0 雙協議實作。
  3. **消費端毒丸訊息防護**：自動裝配 `MessageRecoverer`（支援 `RejectAndDontRequeueRecoverer` 與 `RepublishMessageRecoverer` 死信轉發切換）並預設停用無限 `requeue`（`defaultRequeueRejected=false`）。
  4. **Publisher Confirms & Returns 統一觀測回呼**：於 AMQP 0.9.1 `RabbitTemplate` 自動掛載 NACK 與 Unroutable 路由遺失告警日誌（含 `X-Trace-Id`）。
  5. **延遲佇列拓撲輕量建構工具 (`DelayQueueTopology`)**：以一行 `Declarables` 工廠方法宣告完整 TTL 緩衝佇列與目標工作佇列（支援預設 Direct Exchange 與自訂 DLX 雙重載）。

---

### P1：`blcpgt-infra-starter-redis`（Redisson 4.x 路線 B 獨立切片 — 已完成）
- **完整設計規格書**：[blcpgt-infra-starter-redis-架構與規格設計手冊.md](./03-子模組設計/redis/blcpgt-infra-starter-redis-架構與規格設計手冊.md)
- **邊界紅線**：除純 Java `blcpgt-infra-core`（異常基底）外，**絕不依賴** `jpa`、`kafka`、`rabbitmq`、`id`、`web` 等任何其他子模組。
- **核心設計**：
  - `DistributedLockOperator`（Redisson `RLock` Watchdog 自動續期 + 公平鎖 + Pub/Sub 喚醒）
  - `RateLimiter`（Redisson `RRateLimiter` 分散式令牌桶）
  - `CacheOperator`（`StringRedisTemplate` + Jackson 3 純 JSON + TTL Jitter + 空值防穿透 + 單飛防擊穿）
  - `IdempotencyStore`（`StringRedisTemplate` `SET NX EX` + 異常釋放）

---

### P2：`blcpgt-infra-starter-amqp`（跨 Broker 通用 AMQP 1.0 獨立切片）
- **背景與區隔**：
  - 現有 `blcpgt-infra-starter-rabbitmq` 已透過雙 Adapter 同時支援 RabbitMQ 的 AMQP 0.9.1（`RabbitTemplate`）與 RabbitMQ 4.x 原生 AMQP 1.0（`spring-rabbitmq-client` / `RabbitAmqpTemplate`）。
  - 本 Backlog 項目則面向**不限於 RabbitMQ 的跨廠商通用 AMQP 1.0 Broker**（如 Apache ActiveMQ Artemis、Azure Service Bus、Solace PubSub+、AWS Amazon MQ 以及 RabbitMQ 4.x），基於 Spring Boot 4.2 全新拆分的 `spring-boot-starter-amqp`（底層 `spring-amqp-client` + `Apache Qpid ProtonJ2`）。
- **核心設計藍圖**：
  - `application/port/`：`AmqpMessagePublisher`（約束共用 `core.BaseEvent`，支援同步／非同步 `CompletableFuture<Boolean>` 投遞與 `Duration` TTL 設定）。
  - `iface/`：`BaseAmqpEventHandler<E>`（內建 `@AmqpListener` + Jackson 3 反序列化 + MDC `X-Trace-Id` 透傳與冪等預留）。
  - `infra/adapter/`：`AmqpMessagePublisherImpl`（封裝 Spring Boot 4.2 `AmqpClient` Fluent API）。
  - `config/`：`AmqpSdkAutoConfiguration`、`AmqpSdkProperties`（`blcpgt.amqp.*`）。

---

### P3：跨 MQ 事件契約抽離與消費端冪等擴充
- **背景**：目前 `BaseEvent` 已上提至 `blcpgt-infra-core` 由 Kafka 與 RabbitMQ 共用；`EventMessage` Record 與 `BaseEventHandler` 均已去除 Kafka 字眼，並預留 `isDuplicate()` / `markProcessed()` 擴充點。
- **後續演進**：
  1. 待 RabbitMQ / 通用 AMQP 1.0 皆全面採用 JSON 事件封裝模式後，評估將 `EventMessage` 上提至 `blcpgt-infra-core` 統一事件封裝標準。
  2. 提供可選的冪等儲存策略 SPI（如 `EventIdempotencyStore`），實作 Redis `SETNX + TTL` 與關聯式資料庫冪等表兩套預設 Adapter。

---

### P4：`blcpgt-infra-starter-s3blob`（S3 協議中立物件儲存獨立切片 — 已完成）
- **完整設計規格書**：[blcpgt-infra-starter-s3blob-架構與規格設計手冊.md](./03-子模組設計/s3blob/blcpgt-infra-starter-s3blob-架構與規格設計手冊.md)
- **核心痛點**：以標準 S3 協議（AWS SDK for Java v2）解除微服務對特定雲端或自架儲存廠商 SDK 的強耦合，只改 YAML 配置即可無痛切換 AWS S3 / MinIO / RustFS / Ceph RGW / Cloudflare R2 / 阿里雲 OSS（S3 模式），並統一大檔案自動分片上傳、串流下載與內外網分離預簽名網址（Presigned URL）。
- **預計精簡六角形結構**：
  - `application/port/`：`BlobStorageOperator`（CRUD / 串流 / 分片 / 批次刪除 / 複製 / 列舉）、`BlobPresignOperator`（直傳／下載預簽名）、`BlobKeyNamingStrategy`（命名策略 SPI）。
  - `application/contract/`：`UploadBlobCommand`、`BlobObjectMetadata`、`BlobObjectSummary`、`BlobObjectStream`、`PresignedBlobUrl`。
  - `infra/support/`：`BlobKeySanitizer`（防 `../` 路徑穿越與 `key-prefix` 隔離）、`DateUuidBlobKeyNamingStrategy`。
  - `infra/adapter/`：`S3BlobStorageOperatorImpl`、`S3BlobPresignOperatorImpl`（獨立 `public-endpoint` `S3Presigner`）。

---

### P5：`blcpgt-infra-starter-excel`（低記憶體 Excel 串流切片）
- **核心痛點**：解決傳統 Apache POI 處理數十萬筆報表時容易觸發 OOM 的問題。
- **預計精簡六角形結構**：
  - `application/port/`：`ExcelExporter`、`ExcelImporter`、`ExcelRowValidator<T>`（逐行校驗 SPI）。
  - `application/contract/`：`ExcelExportResult`、`ExcelImportResult`。
  - `infra/adapter/`：`EasyExcelExporter`、`EasyExcelImporter`（SAX 串流讀寫）。

---

### P6：`blcpgt-infra-starter-pdf`（PDF 文件與報表生成切片）
- **核心痛點**：滿足電子發票、合約、對帳單與業務證書的模板化生成、中文字型相容與防偽水印需求。
- **預計精簡六角形結構**：
  - `application/port/`：`PdfGenerator`（`generateFromHtml` / `generateFromTemplate`）、`PdfWatermarkProcessor`（水印／簽章後處理 SPI）。
  - `application/contract/`：`PdfRenderCommand`。
  - `infra/adapter/`：`OpenHtmlPdfGenerator`（內建中文字型載入與快取）。
