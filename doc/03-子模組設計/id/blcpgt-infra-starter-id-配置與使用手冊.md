# `blcpgt-infra-starter-id` 配置與使用手冊 (Quick Start & User Guide)

> **適用對象**：引入 `blcpgt-infra-starter-id` 的下游業務微服務開發者  
> **環境需求**：Java 21 ｜ Spring Boot 4.2.0 ｜ （選配）Spring Data JPA（僅使用 `SequenceGenerator` 時需要）  
> **延伸閱讀**：
> - 模組精簡六角形架構與 14 項測試矩陣請參閱 [blcpgt-infra-starter-id-子模組介紹與設計手冊.md](./blcpgt-infra-starter-id-子模組介紹與設計手冊.md)
> - Snowflake 位元佈局、時鐘回撥與 DB 悲觀鎖短交易原理請參閱 [blcpgt-infra-starter-id-雙發號體系深度設計手冊.md](./blcpgt-infra-starter-id-雙發號體系深度設計手冊.md)

---

## Step 1：引入 Maven 依賴 (`pom.xml`)

透過 `blcpgt-infra-bom` 統一鎖定版本後，只需引入 `blcpgt-infra-starter-id`（完全獨立，不強制拉入 `core` 或資料庫依賴）：

```xml
<!-- 1. 導入 SDK BOM 統一管理版號 -->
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

<!-- 2. 引入 ID 獨立切片 -->
<dependencies>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-id</artifactId>
    </dependency>

    <!-- (選配) 若需使用 DB 悲觀鎖連續流水號 SequenceGenerator，微服務須具備 JPA 依賴（例如 blcpgt-infra-starter-jpa） -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-jpa</artifactId>
    </dependency>
</dependencies>
```

---

## Step 2：配置 `application.yml`

以下皆具備開箱預設值，微服務可依部署環境按需調整：

```yaml
blcpgt:
  id:
    # 1. 雪花演算法配置 (IdGenerator)
    snowflake:
      auto-fingerprint: true   # 預設 true：自動依 MAC + PID 推算 workerId/datacenterId (適合容器/K8s)
      # 若為固定主機部署，可顯式指定 0 ~ 31（兩者皆填寫時覆蓋自動推算）
      # worker-id: 1
      # datacenter-id: 1

    # 2. 資料庫連續流水號配置 (SequenceGenerator，需有 JPA 環境)
    sequence:
      enabled: true            # 是否啟用 DB 連續流水號生成器 (預設: true)
      default-tenant-id: DEFAULT
```

### `blcpgt.id.*` 配置屬性對照表

| 配置鍵 | 型別 | 預設值 | 說明 |
| :--- | :---: | :---: | :--- |
| `blcpgt.id.snowflake.auto-fingerprint` | `boolean` | `true` | 是否啟用自適應 MAC + PID 指紋推算節點 ID。 |
| `blcpgt.id.snowflake.worker-id` | `Long` | `null` | 顯式指定工作節點 ID（範圍 `0 ~ 31`，須與 `datacenter-id` 同時設定）。 |
| `blcpgt.id.snowflake.datacenter-id` | `Long` | `null` | 顯式指定機房資料中心 ID（範圍 `0 ~ 31`）。 |
| `blcpgt.id.sequence.enabled` | `boolean` | `true` | 是否啟用 `DatabaseSequenceGenerator`；無資料庫環境即使為 `true` 也會自動跳過不裝配。 |
| `blcpgt.id.sequence.default-tenant-id` | `String` | `DEFAULT` | `infra_sequence` 複合主鍵之預設租戶標識。 |

---

## Step 3：資料庫建表 DDL（僅使用 `SequenceGenerator` 時參考）

開發環境若設定 `spring.jpa.hibernate.ddl-auto: create / update`，Hibernate 會透過 `SequenceEntityRegistrar` 自動建立 `infra_sequence` 資料表。正式環境採手動 DDL / Flyway 管控時，請參考以下建表語句（MySQL 8）：

```sql
CREATE TABLE IF NOT EXISTS infra_sequence (
    biz_code   VARCHAR(64) NOT NULL COMMENT '業務識別代碼 (如 TASK, ORDER)',
    tenant_id  VARCHAR(64) NOT NULL COMMENT '租戶識別碼 (預設 DEFAULT)',
    seq_value  BIGINT      NOT NULL COMMENT '當前已派發最大流水序號',
    reset_date DATETIME    NOT NULL COMMENT '最後歸零日期 (跨日自動歸零)',
    PRIMARY KEY (biz_code, tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分散式業務連續流水號取號表';
```

---

## Step 4：在業務服務中使用雙發號器

### 選型速查
- **資料庫主鍵（Primary Key / Aggregate ID）** $\rightarrow$ 注入 **`IdGenerator`**（64-bit 雪花 ID，純記憶體極速產生）。
- **給使用者看的單號（如訂單號、工單號、發票流水號）** $\rightarrow$ 注入 **`SequenceGenerator`**（嚴格連續不跳號、跨日歸零）。

```java
@Service
public class OrderCommandService {

    private final IdGenerator idGenerator;
    private final SequenceGenerator sequenceGenerator;

    public OrderCommandService(IdGenerator idGenerator, SequenceGenerator sequenceGenerator) {
        this.idGenerator = idGenerator;
        this.sequenceGenerator = sequenceGenerator;
    }

    @Transactional
    public OrderCreatedResult createOrder(CreateOrderCommand command) {
        // 1. 產生 64-bit 雪花主鍵 (如: 385403844634460160L)
        long orderId = idGenerator.nextId();

        // 2. 產生帶前綴與日期的嚴格連續業務單號 (如: ORD-20261226-000001)
        String orderNo = sequenceGenerator.nextCode("ORDER", "ORD", 6);

        // 3. 若僅需純數字序號 (如: 1, 2, 3...)
        // long seq = sequenceGenerator.nextSequence("ORDER");

        // 4. 若需帶前綴的雪花唯一碼 (如: TRACE385403844634460160)
        // String traceCode = idGenerator.nextCode("TRACE");

        // ... 建構領域聚合根並持久化
    }
}
```

---

## Step 5：單元測試撰寫範本

在 UseCase 單元測試中直接 Mock `IdGenerator` 與 `SequenceGenerator` 介面即可，完全不依賴真實資料庫或時間：

```java
@ExtendWith(MockitoExtension.class)
class OrderCommandServiceTest {

    @Mock
    private IdGenerator idGenerator;

    @Mock
    private SequenceGenerator sequenceGenerator;

    @Test
    void shouldCreateOrderWithSnowflakeIdAndBusinessCode() {
        when(idGenerator.nextId()).thenReturn(1795874553370L);
        when(sequenceGenerator.nextCode("ORDER", "ORD", 6)).thenReturn("ORD-20261226-000001");
        // ... 呼叫 UseCase 並斷言結果
    }
}
```

---

## Step 6：常見問題與避坑指南 (FAQ)

| 常見現象 | 原因說明 | 建議解法 |
| :--- | :--- | :--- |
| **啟動時找不到 `SequenceGenerator` Bean** | 微服務未引入 JPA 依賴，或未配置 DataSource 導致容器中沒有 `EntityManagerFactory`。 | 確認已引入 `blcpgt-infra-starter-jpa`（或 `spring-boot-starter-data-jpa`）並配置 `spring.datasource.*`；若該服務確實不需要 DB 流水號，改注入 `IdGenerator` 即可。 |
| **自訂 `@EntityScan` 導致找不到 `infra_sequence` 實體** | 下游若手動加上 `@EntityScan("com.mybiz...")`，可能覆蓋自動掃描清單。 | 在主啟動類補上 `@EnableInfraSequence`，或在 `@EntityScan` 中加入 `com.blcpgt.sdk.id.infra.persistence.entity`。 |
| **雪花 ID 傳到前端 JavaScript 發生精度遺失** | JS `Number` 最大安全整數為 $2^{53}-1$（16 位），64-bit 雪花 ID 為 18～19 位。 | 對外 REST Response Resource 建議將 ID 欄位轉為 `String` 回傳（參考 `demo-service` 的 `TaskCreatedResource`）。 |
| **想替換為 Redis / Leaf 發號實作** | SDK 所有 Bean 皆標註 `@ConditionalOnMissingBean`。 | 下游直接註冊自訂 `IdGenerator` 或 `SequenceGenerator` `@Bean` 即可自動覆蓋預設實作。 |
