# `blcpgt-infra-starter-id` (分散式 ID 與業務流水號發號器 Starter)

`blcpgt-infra-starter-id` 是基於 **Spring Boot 4.2.0** 與 **六角架構（Ports & Adapters）** 打造的企業級發號基礎設施模組。它同時具備 **分散式雪花主鍵（Twitter Snowflake ID）** 與 **基於資料庫悲觀排他鎖的業務連續流水號（DB Sequence）** 兩種發號能力，滿足企業在微服務架構中「高吞吐無狀態主鍵」與「強業務語意連續單號」的雙重需求。

---

## 一、設計背景與架構痛點解析

在分散式與微服務架構中，採用傳統資料庫自增（`AUTO_INCREMENT`）或一般隨機 UUID 常帶來以下嚴重問題：

1. **JPA / Hibernate 批次效能徹底崩潰**：  
   JPA 規範對於 `GenerationType.IDENTITY` 的實體，被迫在 `persist()` 當下立即執行單筆 SQL `INSERT` 以獲取回填主鍵，這會直接打斷 JDBC Batching 批次寫入機制，導致數千筆資料插入時效能驟降數十倍。  
   👉 **本模組解法**：在記憶體建立實體時即賦予確定性的 64-bit 雪花 ID，支援 JDBC Batching 極限吞吐。
2. **Seata 分散式事務 (AT 模式) 前置鏡像需求**：  
   在發起跨微服務全局事務前，業務聚合根必須在落庫前就具備確定性主鍵，以利於在 RPC 請求頭、領域事件（Domain Event）及 `undo_log` 回滾日誌中精確定位資料。
3. **捍衛 DDD 聚合根生命週期完整性 (Invariants)**：  
   聚合根在記憶體中建立（In-Memory Creation）之初就必須擁有唯一識別碼（Aggregate ID），而非等到資料庫持久化後才延遲取得。
4. **財務與合規單號不允許跳號與格式混亂**：  
   對外展示給客戶、發票或外部系統的單號（如 `ORD-20261128-000001`），必須具備「嚴格單調連續（零跳號）」與「每日跨日自動歸零重置」的強約束。

---

## 二、六角架構雙 Port 設計（介面分類）

本模組揚棄了互斥的單一策略模式（二選一），採用 **「介面分類」** 設計，允許同一個微服務按需注入兩種互不干擾的發號能力：

```mermaid
flowchart TD
    subgraph StarterPort ["blcpgt-infra-starter-id 對外介面 Port"]
        IdPort["IdGenerator<br/>- nextId(): long<br/>- nextCode(prefix): String"]
        SeqPort["SequenceGenerator<br/>- nextSequence(key): long<br/>- nextCode(key, prefix, len): String"]
    end

    subgraph StarterImpl ["blcpgt-infra-starter-id 預設適配器實作"]
        SnowflakeAdapter["SnowflakeIdGenerator<br/>(封裝 SnowflakeIdGenerator)<br/>【無狀態 / 400萬+ TPS / 64-bit Long】"]
        DBSequenceAdapter["DatabaseSequenceGenerator<br/>(封裝行級悲觀鎖取號)<br/>【有狀態 / 單調連續 / 支援每日歸零】"]
    end

    subgraph DownstreamBiz ["業務應用服務 例如 OrderApplicationService"]
        BizService["注入 IdGenerator 產生 order.id (內部主鍵)<br/>注入 SequenceGenerator 產生 order.orderNo (業務編號)"]
    end

    IdPort -.-> SnowflakeAdapter
    SeqPort -.-> DBSequenceAdapter
    SnowflakeAdapter --> BizService
    DBSequenceAdapter --> BizService
```

| 比較維度 | `IdGenerator` (雪花演算法) | `SequenceGenerator` (資料庫取號) |
| :--- | :--- | :--- |
| **對應實體屬性** | 內部持久化技術主鍵 (`id`) | 對外展示業務單號 (`orderNo` / `invoiceNo`) |
| **回傳格式** | 64-bit Long（如 `1795874553370`） | 格式化字串（如 `ORD-20261128-000001`） |
| **連續性** | 不保證連續（依時間戳與毫秒序號遞增） | **嚴格單調連續、零跳號** |
| **歸零機制** | 無歸零（趨勢遞增，可用 69.7 年） | **支援跨日原子歸零 (`resetDate`)** |
| **效能等級** | **極致吞吐**（單機單執行緒每秒突破 400 萬筆） | 受限於 DB 行鎖與磁碟 I/O（每秒千級） |
| **環境依賴** | **100% 純記憶體運算**，零資料庫依賴 | 依賴關聯式資料庫（JPA / 行級排他鎖） |

---

## 三、下游微服務如何引入 (Maven GAV)

在下游業務微服務的 `pom.xml` 中引入（若已引入 `blcpgt-infra-bom` 則無須寫版本號）：

```xml
<dependencies>
    <!-- 引入 ID 與流水號基礎設施 Starter -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-id</artifactId>
    </dependency>
</dependencies>
```

---

## 四、外部化配置規範 (`application.yml`)

下游微服務可透過 `application.yml` 自由控制發號器行為：

```yaml
blcpgt:
  id:
    # 1. 雪花演算法配置
    snowflake:
      auto-fingerprint: true  # 預設 true：由本機網卡 MAC + JVM PID 自動推算節點 ID (本地/容器化免配置)
      # 若在生產環境需由 Kubernetes StatefulSet 或 ConfigMap 固定節點時，可顯式指定：
      # worker-id: 1          # 工作節點 ID (0 ~ 31)
      # datacenter-id: 1      # 機房資料中心 ID (0 ~ 31)

    # 2. 資料庫取號鎖配置
    sequence:
      enabled: true           # 是否啟用 DB 流水號取號（預設 true，需搭配 JPA 資料來源）
      default-tenant-id: DEFAULT # 預設多租戶標識
```

---

## 五、在業務微服務中的使用範例

### 1. 開箱即用（Zero-Configuration）
本 Starter 遵循 Spring Boot 開箱即用原則，已透過 `EntityScanPackages` 自動註冊取號實體，並採用標準 `EntityManagerFactory` 進行悲觀排他鎖取號：
* **零配置啟動**：下游微服務主類別**完全無需標註**任何 `@EnableJpaRepositories` 或 `@EntityScan`，只要基本的 `@SpringBootApplication` 即可直接注入使用！
* **可選標註**：若希望顯式語意化聲明，亦可在啟動類標註 `@EnableInfraSequence`。

```java
@SpringBootApplication
public class OrderApplication {
    public static void main(String[] args) {
        SpringApplication.run(OrderApplication.class, args);
    }
}
```

### 2. 注入並使用發號器

```java
@Service
@RequiredArgsConstructor
public class OrderApplicationService {

    // 1. 注入雪花演算法生成器 (產生實體聚合根技術主鍵)
    private final IdGenerator idGenerator;

    // 2. 注入資料庫取號流水號生成器 (產生每日連續訂單單號)
    private final SequenceGenerator sequenceGenerator;

    @Transactional
    public OrderCreatedResource createOrder(CreateOrderCommand cmd) {
        // A. 透過雪花演算法取得聚合根主鍵 (記憶體中賦予，支援 Seata 前置鏡像與 JPA Batch)
        long orderId = idGenerator.nextId();

        // B. 透過 DB 悲觀行鎖取得當日連續業務單號 (例如: "ORD-20261128-000001")
        String orderNo = sequenceGenerator.nextCode("ORDER", "ORD", 6);

        // C. 建立聚合根
        Order order = Order.create(orderId, orderNo, cmd.getCustomerId(), cmd.getAmount());
        orderRepository.save(order);

        return new OrderCreatedResource(orderId, orderNo);
    }
}
```

---

## 六、資料庫取號資料表 DDL 語法

若下游微服務啟用 `SequenceGenerator`，需在資料庫建立取號控制表（預設表名為 `infra_sequence`）：

### MySQL DDL：
```sql
CREATE TABLE IF NOT EXISTS `infra_sequence` (
    `biz_code` VARCHAR(64) NOT NULL COMMENT '業務類型代碼 (如 ORDER, INVOICE)',
    `tenant_id` VARCHAR(64) NOT NULL DEFAULT 'DEFAULT' COMMENT '多租戶識別碼',
    `seq_value` BIGINT NOT NULL DEFAULT 0 COMMENT '當前累積流水號',
    `reset_date` DATETIME NOT NULL COMMENT '流水號重置日 (跨日判定基準)',
    PRIMARY KEY (`biz_code`, `tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='業務流水號取號鎖控制表';
```

---

## 七、核心演算法細節與時鐘回撥防禦

### 1. 雪花演算法 64-bit 二進位結構
- **符號位 (1 bit)**：固定為 0（保證產出的 ID 為正整數）。
- **時間戳差值 (41 bits)**：儲存自自定義基準 Epoch（`2024-01-01 00:00:00 UTC`）以來的毫秒差，可用約 **69.7 年**。
- **資料中心 ID (5 bits)**：支援 32 個資料中心機房（0 ~ 31）。
- **機器節點 ID (5 bits)**：支援 32 台工作節點機器（0 ~ 31）。
- **毫秒內流水號 (12 bits)**：每毫秒內支援產生 **4096 筆** 不重複 ID。

### 2. 時鐘回撥 (Clock Drift) 雙階防禦
- **微小時鐘抖動 (offset &le; 5ms)**：執行緒透過等待追平時間戳後繼續發號，避免不必要的系統報錯。
- **重大時鐘回撥 (offset &gt; 5ms)**：拋出 `IllegalStateException` 硬性阻斷，拒絕發號以防重複 ID 污染金融資產數據。

### 3. 資料庫取號鎖的獨立事務防護 (`Propagation.REQUIRES_NEW`)
`DatabaseSequenceGenerator` 在取號時標註 `REQUIRES_NEW` 獨立事務。取號完成後**立即 Commit 釋放行級排他鎖**，防止外部長事務佔用行鎖導致高並發下的鎖等待逾時（Lock Wait Timeout）。
