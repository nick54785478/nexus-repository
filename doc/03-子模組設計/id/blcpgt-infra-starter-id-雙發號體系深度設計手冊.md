# `blcpgt-infra-starter-id` 雙發號體系深度設計手冊 (Snowflake 64-bit vs DB 悲觀鎖連續流水號)

> **模組座標**：`com.blcpgt.sdk:blcpgt-infra-starter-id:1.0.0-SNAPSHOT`  
> **技術基準**：Java 21 ｜ Spring Boot 4.2.0 ｜ Twitter Snowflake 64-bit ｜ JPA `PESSIMISTIC_WRITE` + `REQUIRES_NEW`  
> **延伸閱讀**：
> - 模組精簡六角形分層與測試矩陣請參閱 [blcpgt-infra-starter-id-子模組介紹與設計手冊.md](./blcpgt-infra-starter-id-子模組介紹與設計手冊.md)
> - 下游微服務配置與接入範本請參閱 [blcpgt-infra-starter-id-配置與使用手冊.md](./blcpgt-infra-starter-id-配置與使用手冊.md)

---

## 一、為什麼微服務需要「雙發號體系」？

在分散式微服務與 DDD 實踐中，單一發號策略無法同時滿足「超高併發技術主鍵」與「人類可讀且嚴格連續的業務單號」兩種截然不同的需求：

### 1. 為什麼捨棄資料庫 `AUTO_INCREMENT`？
1. **破壞 Hibernate JDBC Batching**：使用 `GenerationType.IDENTITY` 時，JPA 在 `persist()` 當下被迫立即發送單筆 `INSERT` 取得自增 ID，批次寫入最佳化完全失效。
2. **違背 DDD 聚合根完整性**：領域聚合根在記憶體建立當下（In-Memory Creation）就應擁有合法主鍵，而非等到落庫後才回填；否則在持久化前無法建立攜帶實體 ID 的領域事件。
3. **不利分庫分表與分散式交易（如 Seata AT）**：跨庫容易主鍵碰撞，且全局交易前置鏡像需要預先確定的主鍵。

### 2. 為什麼不能全用雪花 ID 當商務單號？
1. **可讀性低**：18～19 位長整數（如 `385403844634460160`）不適合印在對帳單、發票、客服工單上供人眼核對。
2. **無法保證嚴格不跳號與跨日歸零**：雪花 ID 隨時間戳推進必然跳號，無法滿足「每日從 `000001` 連續起算」的商務與稽核需求。

### 3. 雙發號體系全面對照表

| 比較維度 | 體系一：`IdGenerator`（Snowflake 64-bit） | 體系二：`SequenceGenerator`（DB 悲觀鎖流水號） |
| :--- | :--- | :--- |
| **對應實作類別** | [SnowflakeIdGenerator.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-id/src/main/java/com/blcpgt/sdk/id/infra/adapter/SnowflakeIdGenerator.java) | [DatabaseSequenceGenerator.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-id/src/main/java/com/blcpgt/sdk/id/infra/adapter/DatabaseSequenceGenerator.java) |
| **鍵值角色** | **代理主鍵 (Surrogate Key)**：資料表 `PRIMARY KEY`、關聯外鍵、事件關聯 ID | **自然／業務鍵 (Business Key)**：訂單號、任務單號、發票流水號 |
| **產出格式範例** | `385403844634460160L`（64-bit 正長整數） | `TSK-20261226-000001`（前綴 + 日期 + 補零連續序號） |
| **核心技術機制** | 純記憶體位元位移運算 + `synchronized` | `infra_sequence` 表 + `PESSIMISTIC_WRITE` (`FOR UPDATE`) + `REQUIRES_NEW` |
| **吞吐效能** | 單機 **400 萬+ TPS**（單毫秒上限 4,096 筆，零網路 I/O） | 受限於單行 DB 短交易鎖（百～千級 TPS，按 `biz_code` + `tenant_id` 分行隔離） |
| **遞增與連續性** | **趨勢遞增**（利於 InnoDB B+Tree 順序寫入），但不連續 | **嚴格單調連續遞增**，且跨日自動歸零重算 |
| **依賴需求** | 零外部依賴（純 Java） | 需關聯式資料庫與 JPA `EntityManagerFactory` |

---

## 二、機制一深度解析：Snowflake 64-bit 雪花演算法 (`SnowflakeIdGenerator`)

### 1. 64-bit 二進位結構佈局 (Bit Layout)

```text
+------+------------------------------------------+----------------+---------------+--------------------+
| 1bit |                 41 bits                  |     5 bits     |     5 bits    |       12 bits      |
+------+------------------------------------------+----------------+---------------+--------------------+
| 符號位| 時間戳毫秒差 (timestamp - twepoch)        | datacenterId   |   workerId    |      sequence      |
| (0)  | 0 ~ 2,199,023,255,551 (可用約 69.7 年)    | 0 ~ 31 (32區)  | 0 ~ 31 (32台) | 0 ~ 4095 (4096/ms) |
+------+------------------------------------------+----------------+---------------+--------------------+
```

- **自定義基準時間戳 (`twepoch`)**：`1704067200000L`（`2024-01-01 00:00:00 UTC`），從 2024 年起算可穩定使用至 **2093 年**。
- **位元組合公式**：
  ```java
  ((timestamp - twepoch) << 22)
          | (datacenterId << 17)
          | (workerId << 12)
          | sequence
  ```
- **InnoDB B+Tree 友善性**：高位為遞增時間戳，寫入 MySQL 主鍵索引時幾乎只會往右側葉節點追加，大幅減少隨機 UUID 造成的頁分裂（Page Split）。

### 2. 自適應節點指紋推算 (Adaptive Fingerprint)
當部署於 Kubernetes / Docker 未顯式設定 `worker-id` 與 `datacenter-id` 時，無參建構子自動推算：
1. **`datacenterId` (`0 ~ 31`)**：讀取本機網卡 MAC 位址末 2 位元組進行位元遮罩與取餘計算；若容器無法取得網卡則安全降級為 `1L`。
2. **`workerId` (`0 ~ 31`)**：串接 `datacenterId` 與當前 JVM 進程 PID（`ManagementFactory.getRuntimeMXBean().getName()`），取 `hashCode() & 0xffff` 後對 32 取餘；異常時降級為 `1L`。
3. **正式大型叢集建議**：若同機房副本數較多，建議於部署清單顯式配置 `blcpgt.id.snowflake.worker-id` 與 `datacenter-id`（`0 ~ 31`），徹底杜絕雜湊碰撞機率。

### 3. NTP 時鐘回撥防禦與同毫秒溢位處理流程

```mermaid
flowchart TD
    Start["呼叫 nextId() synchronized"] --> ReadTime["取得當前系統毫秒 timestamp"]
    ReadTime --> CheckDrift{"timestamp < lastTimestamp ?"}

    CheckDrift -->|"是 (發生時鐘回撥)"| CalcOffset["計算 offset = lastTimestamp - timestamp"]
    CalcOffset --> CheckMax{"offset <= 5ms ?"}
    CheckMax -->|"否 (嚴重回撥)"| ThrowFatal["立即拋出 IllegalStateException<br/>硬性阻斷防重複 ID"]
    CheckMax -->|"是 (微小抖動)"| WaitDouble["wait(offset << 1) 追平時間"]
    WaitDouble --> Recheck{"重檢 timestamp < lastTimestamp ?"}
    Recheck -->|"仍落後"| ThrowFatal
    Recheck -->|"已追平"| SameMs

    CheckDrift -->|"否 (時間正常)"| SameMs{"timestamp == lastTimestamp ?"}
    SameMs -->|"是 (同毫秒)"| IncSeq["sequence = (sequence + 1) & 4095"]
    IncSeq --> CheckOverflow{"sequence == 0 ?"}
    CheckOverflow -->|"是 (本毫秒 4096 筆已滿)"| SpinNext["tilNextMillis() 自旋等待下一毫秒"]
    CheckOverflow -->|"否"| UpdateLast["lastTimestamp = timestamp"]
    SpinNext --> UpdateLast

    SameMs -->|"否 (新毫秒)"| ResetSeq["sequence = 0L"] --> UpdateLast
    UpdateLast --> Assemble["位元左移 OR 拼裝 64-bit Long 回傳"]
```

---

## 三、機制二深度解析：資料庫行級悲觀鎖連續流水號 (`DatabaseSequenceGenerator`)

### 1. 資料表模型與行鎖隔離設計 (`infra_sequence`)
實體定義於 [Sequence.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-id/src/main/java/com/blcpgt/sdk/id/infra/persistence/entity/Sequence.java) 與 [SequencePrimaryKey.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-id/src/main/java/com/blcpgt/sdk/id/infra/persistence/entity/SequencePrimaryKey.java)：

| 欄位名稱 | 實體屬性 | 型別 | 角色與設計意義 |
| :--- | :--- | :--- | :--- |
| `biz_code` | `pk.bizCode` | `VARCHAR(64)` | **複合主鍵 1**：業務類型代碼（如 `TASK`、`ORDER`、`INVOICE`），不同業務各自鎖獨立資料列，互不干擾。 |
| `tenant_id` | `pk.tenantId` | `VARCHAR(64)` | **複合主鍵 2**：租戶標識（預設 `DEFAULT`），原生預留 SaaS 多租戶獨立編號與行鎖隔離。 |
| `seq_value` | `value` | `BIGINT` | 當前已派發的最大連續流水序號（從 `0` 起算，每次取號 `addOne()`）。 |
| `reset_date` | `resetDate` | `DATETIME` | 最後一次歸零日期（當日 `00:00:00`），用於跨日判定。 |

### 2. 為什麼一定要搭配 `Propagation.REQUIRES_NEW` 獨立短事務？
- **不採用 `REQUIRES_NEW` 的風險**：若取號沿用外層業務交易，外層可能還要執行外部 RPC、寫多張表或發送 MQ（耗時數百毫秒），導致 `SELECT ... FOR UPDATE` 行鎖被長事務長時間佔據，高併發下所有同業務開單請求全部排隊逾時。
- **採用 `REQUIRES_NEW` 的效果**：每次 `nextSequence()` 掛起外層交易、開啟獨立微秒級短事務，完成「加行鎖 $\rightarrow$ 跨日檢查 $\rightarrow$ `+1` $\rightarrow$ `flush` $\rightarrow$ 立即 `commit` 釋放行鎖」，將鎖持有時間壓縮至極致。
- **語意取捨說明**：若外層業務交易後續發生 Rollback，已提交的該筆序號不會回退（與資料庫 Sequence 物件行為一致），但可確保絕不重複發號且絕不阻塞其他併發請求。

### 3. 取號與跨日歸零執行時序圖

```mermaid
sequenceDiagram
    autonumber
    participant Biz as 業務服務 (外層 Transaction)
    participant SeqGen as DatabaseSequenceGenerator (REQUIRES_NEW)
    participant EM as Shared EntityManager
    participant DB as RDBMS (infra_sequence)

    Biz->>SeqGen: nextCode("TASK", "TSK", 6)
    Note over SeqGen: 掛起外層交易，開啟獨立短交易
    SeqGen->>EM: find(Sequence, PK("TASK","DEFAULT"), PESSIMISTIC_WRITE)
    EM->>DB: SELECT ... FROM infra_sequence WHERE ... FOR UPDATE
    alt 首次使用該 biz_code (查無紀錄)
        SeqGen->>EM: persist(new Sequence(pk)) -> flush() -> refresh(PESSIMISTIC_WRITE)
        EM->>DB: INSERT INTO infra_sequence (value=0, reset_date=今日)
    end
    Note over SeqGen: 比較 resetDate 與 LocalDate.now()
    alt lastResetDate.isBefore(today) (已跨日)
        Note over SeqGen: sequence.reset() -> value=0, resetDate=今日 00:00:00
    end
    Note over SeqGen: sequence.addOne() -> value + 1
    SeqGen->>EM: flush()
    EM->>DB: UPDATE infra_sequence SET seq_value=?, reset_date=? WHERE ...
    Note over SeqGen: 獨立短交易立即 COMMIT 並釋放行鎖
    SeqGen-->>Biz: 格式化回傳 "TSK-20261226-000001"
```

### 4. 工程實務注意事項與未來演進邊界
1. **首次初始化併發建議預熱**：對於全新 `biz_code`，若兩台節點在資料表完全無紀錄的同一毫秒同時執行 `INSERT`，可能觸發主鍵衝突；正式上線前建議透過 Flyway / SQL 預先 `INSERT` 各業務初始行（`seq_value = 0`）。
2. **高併發連續號演進空間**：若單一業務單號吞吐需求超過單行 DB 鎖極限（例如秒殺萬級 TPS 仍要短單號），可註冊自訂 `SequenceGenerator` Bean（`@ConditionalOnMissingBean` 自動讓位）替換為 **Redis `INCR` + 每日過期鍵** 或 **號段快取（Leaf-Segment）** 實作，業務層零修改。

---

## 四、實戰黃金搭配：DDD 聚合根雙鍵模式

在標準業務微服務（如 `demo-service` 的 `Task` 聚合根）中，最推薦**同時組合使用兩種發號器**，各司其職：

```java
// 1. 技術主鍵 (Surrogate Key)：供資料庫主鍵索引、外鍵關聯、API Path 與 Kafka Partition Key 使用
TaskId taskId = TaskId.of(idGenerator.nextId()); // 385403844634460160L

// 2. 商務單號 (Business Key)：供前端畫面顯示、客服查詢、報表匯出與跨日統計使用
TaskNo taskNo = TaskNo.of(sequenceGenerator.nextCode("TASK", "TSK", 6)); // TSK-20261226-000001
```

此雙鍵分離架構兼顧了**底層儲存效能（雪花 B+Tree 順序寫入）**與**上層業務可讀性（嚴格連續日重置單號）**。
