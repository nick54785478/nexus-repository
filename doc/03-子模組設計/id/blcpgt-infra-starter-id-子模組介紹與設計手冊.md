# `blcpgt-infra-starter-id` 子模組介紹與設計手冊

> **模組座標**：`com.blcpgt.sdk:blcpgt-infra-starter-id:1.0.0-SNAPSHOT`  
> **技術基準**：Java 21 ｜ Spring Boot 4.2.0 ｜ Snowflake 64-bit ｜ 可選 JPA 悲觀行鎖取號  
> **架構範本**：精簡六角形 SDK 範本（`application/port` / `infra/adapter` / `infra/persistence` / `config`，零 `blcpgt-infra-core` 依賴）  
> **延伸閱讀**：
> - 下游微服務快速接入請參閱 [blcpgt-infra-starter-id-配置與使用手冊.md](./blcpgt-infra-starter-id-配置與使用手冊.md)
> - Snowflake 64-bit 位元結構、時鐘回撥防禦與 DB 行級悲觀鎖深度剖析請參閱 [blcpgt-infra-starter-id-雙發號體系深度設計手冊.md](./blcpgt-infra-starter-id-雙發號體系深度設計手冊.md)

---

## 一、模組定位與核心價值

`blcpgt-infra-starter-id` 是 `blcpgt-infra-sdk` 中專責**分散式主鍵生成（Surrogate Key）與業務連續流水號（Business Key）**的獨立切片模組，完整覆蓋微服務最常見的兩大發號場景。

### 核心解決的開發痛點
1. **消除資料庫 `AUTO_INCREMENT` 瓶頸與 DDD 聚合根先行發號**：透過 64-bit 雪花演算法（`IdGenerator`）於純記憶體產生全域唯一、趨勢遞增之主鍵，聚合根在持久化前即擁有合法 ID，並可安全攜帶 ID 發布領域事件。
2. **容器化零配置節點推算與 NTP 時鐘回撥防禦**：`SnowflakeIdGenerator` 內建自適應 `MAC + PID` 指紋推算 `workerId` / `datacenterId`（亦支援顯式覆寫），並針對 NTP 5ms 內的微幅時鐘回撥提供平滑自旋等待防禦。
3. **高併發嚴格不跳號、跨日自動歸零的商務單號**：`SequenceGenerator`（`DatabaseSequenceGenerator`）直接透過 JPA `EntityManager` 搭配 `LockModeType.PESSIMISTIC_WRITE`（`SELECT ... FOR UPDATE`）行級悲觀排他鎖，確保如 `TSK-20261226-000001` 單號在多實例併發下嚴格遞增且跨日歸零。
4. **無資料庫環境也能獨立運作**：`spring-boot-starter-data-jpa` 宣告為 `<optional>true</optional>`；若微服務無資料庫（如純 Gateway / 推播服務），僅啟用純記憶體 `IdGenerator`，完全不載入 JPA 相關類別。

---

## 二、依賴邊界與責任劃分

### 1. Maven 依賴結構 (`pom.xml`)
- **極致輕量**：核心必選依賴僅為 `spring-boot-autoconfigure`；**零 `blcpgt-infra-core`、零 Kafka、零 RabbitMQ、零 Servlet 依賴**。
- **可選依賴隔離**：`spring-boot-starter-data-jpa` 設為 `<optional>true</optional>`，透過靜態內部配置類 `DatabaseSequenceConfiguration` 與 `@ConditionalOnClass(name = "jakarta.persistence.EntityManagerFactory")` 隔離，確保無 JPA 環境零 `NoClassDefFoundError`。

### 2. 雙發號體系職責劃分

| 比較維度 | `IdGenerator` (`SnowflakeIdGenerator`) | `SequenceGenerator` (`DatabaseSequenceGenerator`) |
| :--- | :--- | :--- |
| **鍵值定位** | 技術主鍵（Surrogate Key，無業務語意） | 業務單號（Natural / Business Key，對外展示） |
| **實作機制** | 純記憶體 64-bit 雪花位元運算 | 資料庫 `infra_sequence` 表 + 行級悲觀寫鎖 (`FOR UPDATE`) |
| **吞吐效能** | 單機 400 萬+ TPS，微秒級無 I/O | 受限於 DB 交易鎖，適用一般業務開單場景 |
| **連續性與可讀性** | 趨勢遞增但不保證嚴格連續（可能跳號） | **嚴格單調連續不跳號**，支援日期前綴與跨日歸零（如 `TSK-20261226-000001`） |
| **外部依賴** | 無（純 Java） | 需具備 JPA `EntityManagerFactory` 與關聯式資料庫 |

---

## 三、精簡六角形內部結構

```text
blcpgt-infra-starter-id/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/blcpgt/sdk/id/
    │   │   ├── application/port/                       # 【應用埠層】
    │   │   │   ├── IdGenerator.java                    # 分散式 64-bit 雪花主鍵 Port (含 default nextCode)
    │   │   │   └── SequenceGenerator.java              # 業務連續流水號 Port (nextSequence / nextCode)
    │   │   ├── infra/                                  # 【基礎設施實作層】
    │   │   │   ├── adapter/
    │   │   │   │   ├── SnowflakeIdGenerator.java       # 純 Java 64-bit 雪花實作 (MAC/PID 指紋 + NTP 回撥防禦)
    │   │   │   │   └── DatabaseSequenceGenerator.java  # 透過共享 EntityManager 行級悲觀鎖取號與跨日歸零
    │   │   │   └── persistence/entity/
    │   │   │       ├── Sequence.java                   # 取號實體 (@Table(name = "infra_sequence"))
    │   │   │       └── SequencePrimaryKey.java         # 複合主鍵 (@Embeddable: bizCode, tenantId)
    │   │   └── config/                                 # 【自動裝配層】
    │   │       ├── IdSdkAutoConfiguration.java         # 條件裝配 IdGenerator (必裝) 與 SequenceGenerator (有 JPA 時裝配)
    │   │       ├── IdSdkProperties.java                # @ConfigurationProperties(prefix = "blcpgt.id")
    │   │       ├── EnableInfraSequence.java            # 可選顯式啟用取號實體掃描註解
    │   │       └── SequenceEntityRegistrar.java        # 自動註冊 infra.persistence.entity 至 JPA EntityScan
    │   └── resources/META-INF/spring/
    │       └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
    └── test/java/com/blcpgt/sdk/id/                    # 【單元測試，共 14 項測試】
        ├── infra/adapter/
        │   ├── SnowflakeIdGeneratorTest.java
        │   └── DatabaseSequenceGeneratorTest.java
        ├── infra/persistence/entity/
        │   └── SequenceEntityTest.java
        └── config/
            ├── IdSdkAutoConfigurationTest.java
            └── IdSdkPropertiesTest.java
```

### 內部元件依賴關係圖

```mermaid
flowchart LR
    subgraph Microservice ["下游業務微服務"]
        Biz["應用服務注入<br/>IdGenerator / SequenceGenerator"]
    end

    subgraph IdStarter ["blcpgt-infra-starter-id 精簡六角形結構"]
        subgraph AppLayer ["application.port"]
            IdPort["IdGenerator"]
            SeqPort["SequenceGenerator"]
        end

        subgraph InfraLayer ["infra 適配與實體層"]
            Snowflake["adapter.SnowflakeIdGenerator<br/>純記憶體 64-bit 位元運算"]
            DbSeq["adapter.DatabaseSequenceGenerator<br/>EntityManager 悲觀寫鎖"]
            SeqEntity["persistence.entity<br/>Sequence / SequencePrimaryKey"]
        end

        subgraph ConfigLayer ["config 自動裝配層"]
            AutoCfg["IdSdkAutoConfiguration<br/>條件隔離裝配"]
            Registrar["SequenceEntityRegistrar<br/>自動註冊 EntityScan"]
            Props["IdSdkProperties<br/>blcpgt.id 配置"]
        end
    end

    Biz --> IdPort & SeqPort
    Snowflake -.->|"implements"| IdPort
    DbSeq -.->|"implements"| SeqPort
    DbSeq --> SeqEntity
    AutoCfg --> Props & Registrar
    AutoCfg -.->|"必裝"| Snowflake
    AutoCfg -.->|"存在 EntityManagerFactory 時裝配"| DbSeq
```

---

## 四、關鍵架構設計決策 (ADR)

### ADR-01：直接透過 `SharedEntityManagerCreator` 操作 JPA，而非額外定義 Spring Data Repository
- **原因**：若在 SDK 內部定義 Spring Data `JpaRepository`，下游微服務必須額外加上 `@EnableJpaRepositories(basePackages = ...)` 才能掃描到 SDK 內的 Repository，極易漏配導致啟動失敗。
- **決策**：`DatabaseSequenceGenerator` 直接注入由 `SharedEntityManagerCreator.createSharedEntityManager(emf)` 建立的執行緒安全共享 `EntityManager`，搭配 `SequenceEntityRegistrar` 自動把 `Sequence` 實體加入 `EntityScanPackages`，達成**下游零 `@EntityScan`、零 `@EnableJpaRepositories` 開箱即用**。

### ADR-02：跨日自動歸零 + 獨立交易語意
- **決策**：`Sequence` 實體以 `(bizCode, tenantId)` 為複合主鍵並記錄 `currentDate` 與 `currentValue`；取號時加 `LockModeType.PESSIMISTIC_WRITE` 悲觀鎖，若偵測到日期已跨日，直接將序號重置為 `1` 並更新日期，確保單號於高併發與跨日瞬間皆不重號、不跳號。

### ADR-03：相容 Spring Boot 3.x 與 4.x 之 `HibernateJpaAutoConfiguration` 載入順序
- **決策**：`IdSdkAutoConfiguration` 同時於 `@AutoConfigureAfter(name = {...})` 宣告 Spring Boot 4.x 新套件 `org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration` 與舊套件名稱，保證 `EntityManagerFactory` 就緒後再評估 `DatabaseSequenceConfiguration`。

---

## 五、單元測試涵蓋矩陣（共 14 項測試）

| 測試類別 | 測試數 | 驗證重點 |
| :--- | :---: | :--- |
| [SnowflakeIdGeneratorTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-id/src/test/java/com/blcpgt/sdk/id/infra/adapter/SnowflakeIdGeneratorTest.java) | 4 | 高併發多執行緒唯一性與趨勢遞增、`workerId`/`datacenterId` 邊界檢核、`nextCode(prefix)` 拼裝、自適應指紋初始化。 |
| [DatabaseSequenceGeneratorTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-id/src/test/java/com/blcpgt/sdk/id/infra/adapter/DatabaseSequenceGeneratorTest.java) | 3 | 首次初始化取號、連續遞增與格式化補零 (`TSK-yyyyMMdd-000001`)、跨日自動歸零重算。 |
| [SequenceEntityTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-id/src/test/java/com/blcpgt/sdk/id/infra/persistence/entity/SequenceEntityTest.java) | 3 | `Sequence` 實體與 `SequencePrimaryKey` 複合主鍵之 `equals`/`hashCode` 與狀態流轉驗證。 |
| [IdSdkAutoConfigurationTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-id/src/test/java/com/blcpgt/sdk/id/config/IdSdkAutoConfigurationTest.java) | 3 | 無 JPA 環境僅裝配 `IdGenerator`、有 `EntityManagerFactory` 時同步裝配 `SequenceGenerator`、顯式指定節點與 `sequence.enabled=false` 停用驗證。 |
| [IdSdkPropertiesTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-id/src/test/java/com/blcpgt/sdk/id/config/IdSdkPropertiesTest.java) | 1 | `blcpgt.id.*` 預設值與外部化屬性綁定驗證。 |
