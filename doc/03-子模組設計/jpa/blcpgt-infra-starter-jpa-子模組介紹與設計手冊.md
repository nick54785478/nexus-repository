# `blcpgt-infra-starter-jpa` 子模組介紹與設計手冊

> **模組座標**：`com.blcpgt.sdk:blcpgt-infra-starter-jpa:1.0.0-SNAPSHOT`  
> **技術基準**：Java 21 ｜ Spring Boot 4.2.0 ｜ Spring Data JPA ｜ Hibernate 7  
> **架構範本**：精簡六角形 SDK 範本（`infra/persistence` / `config`，零 `blcpgt-infra-core` 依賴、回歸原生 `AuditorAware`）  
> **延伸閱讀**：下游微服務快速接入請參閱 [blcpgt-infra-starter-jpa-配置與使用手冊.md](./blcpgt-infra-starter-jpa-配置與使用手冊.md)。

---

## 一、模組定位與核心價值

`blcpgt-infra-starter-jpa` 是 `blcpgt-infra-sdk` 中專責**關聯式資料庫持久化基底與 Spring Data JPA 自動審計**的獨立切片模組，嚴格堅守「只做 JPA 本分、不塞無關跨切面抽象」的極簡哲學。

### 核心解決的開發痛點
1. **統一實體審計骨架 (`BaseEntity`)**：所有下游 ORM 實體繼承 `BaseEntity` 即自動擁有統一的 `id`、`created_at`、`updated_at`、`created_by`、`updated_by` 與 `version` 欄位，由 `AuditingEntityListener` 全自動維護時間戳與操作者。
2. **原生相容分散式雪花 ID（無 `@GeneratedValue`、無全域強制 `@Version`）**：專為 DDD 聚合根「應用層先行發號、Hibernate 6/7 安全持久化」而設計，根絕 `Detached entity with generated id ... has an uninitialized version value 'null'` 經典踩坑。
3. **回歸 Spring Data 原生 `AuditorAware<String>`**：移除多餘的 `UserContextProvider` 包裝，預設自動兜底系統帳號（`SYSTEM`），下游要接真實登入者（Spring Security / JWT）時直接宣告任意名稱之原生 `AuditorAware<String>` Bean 即可無痛接管。
4. **統一泛型倉儲基底 (`BaseRepository<T, ID>`)**：一次整合 `JpaRepository` 與 `JpaSpecificationExecutor`，支援標準 CRUD、分頁排序與動態條件查詢（Specification）及 CQRS Direct DB Projection JPQL。

---

## 二、依賴邊界與責任劃分

### 1. Maven 依賴結構 (`pom.xml`)
- **完全獨立切片**：**零 `blcpgt-infra-core` 依賴、零 Kafka / RabbitMQ / Servlet 依賴**；核心依賴為 `spring-boot-starter-data-jpa`，並以 `runtime` 範圍附帶 `h2` 與 `mysql-connector-j`。
- **`lombok` 設為 `<optional>true</optional>`**：不傳遞污染下游微服務（特別保護下游 DDD 領域層零 Lombok 規範）。

### 2. SDK 與下游微服務的邊界

| 維度 | `blcpgt-infra-starter-jpa` 職責 | 下游微服務職責 |
| :--- | :--- | :--- |
| **資料庫連線與方言** | 不綁定任何 JDBC URL、帳密與 DDL 策略。 | 於 `application.yml` 自行配置 `spring.datasource.*` 與 `spring.jpa.*`。 |
| **ORM 實體與主鍵** | 提供 `BaseEntity` 審計欄位與 64-bit `Long id` 主鍵欄位。 | 業務實體繼承 `BaseEntity`，由應用層透過 `IdGenerator` 指派主鍵；需樂觀鎖的特定實體再自行加 `@Version`。 |
| **審計操作者解析** | 啟用 `@EnableJpaAuditing`，預設提供 `blcpgtAuditorAware` 回傳 `default-user`。 | 尚未接認證時零配置即可使用；接入認證後註冊自訂 `AuditorAware<String>` Bean 自動覆蓋。 |
| **Repository 與投影** | 提供 `BaseRepository<T, ID>` 泛型基底介面。 | 業務 Repository 繼承 `BaseRepository`，自行編寫業務查詢或 CQRS Direct DB Projection (`SELECT new ...View(...)`)。 |

---

## 三、精簡六角形內部結構

```text
blcpgt-infra-starter-jpa/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/blcpgt/sdk/jpa/
    │   │   ├── infra/persistence/                      # 【持久化基礎設施層】
    │   │   │   ├── entity/
    │   │   │   │   └── BaseEntity.java                 # 統一審計抽象實體 (@MappedSuperclass + AuditingEntityListener)
    │   │   │   └── repository/
    │   │   │       └── BaseRepository.java             # 泛型倉儲基底 (JpaRepository + JpaSpecificationExecutor)
    │   │   └── config/                                 # 【自動裝配層】
    │   │       ├── JpaSdkAutoConfiguration.java        # @EnableJpaAuditing + 預設 AuditorAware<String>
    │   │       └── JpaSdkProperties.java               # @ConfigurationProperties(prefix = "blcpgt.jpa")
    │   └── resources/META-INF/spring/
    │       └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
    └── test/java/com/blcpgt/sdk/jpa/                   # 【單元測試，共 6 項測試】
        ├── infra/persistence/entity/
        │   └── BaseEntityTest.java
        └── config/
            ├── JpaSdkAutoConfigurationTest.java
            └── JpaSdkPropertiesTest.java
```

### 內部元件依賴關係圖

```mermaid
flowchart LR
    subgraph Microservice ["下游業務微服務"]
        Entity["業務 ORM Entity<br/>extends BaseEntity"]
        Repo["業務 JpaRepository<br/>extends BaseRepository"]
        CustomAud["(選配) 自訂 AuditorAware<br/>對接 Spring Security / JWT"]
    end

    subgraph JpaStarter ["blcpgt-infra-starter-jpa 精簡結構"]
        subgraph PersistLayer ["infra.persistence"]
            BaseEntity["entity.BaseEntity<br/>id / createdAt / updatedAt / createdBy / updatedBy / version"]
            BaseRepo["repository.BaseRepository<br/>JpaRepository + JpaSpecificationExecutor"]
        end

        subgraph ConfigLayer ["config 自動裝配層"]
            AutoCfg["JpaSdkAutoConfiguration<br/>EnableJpaAuditing + 預設 AuditorAware"]
            Props["JpaSdkProperties<br/>blcpgt.jpa.audit.*"]
        end
    end

    Entity -.->|"extends"| BaseEntity
    Repo -.->|"extends"| BaseRepo
    AutoCfg --> Props
    AutoCfg -.->|"無自訂 Bean 時提供預設 SYSTEM"| BaseEntity
    CustomAud -.->|"有自訂 Bean 時自動取代預設"| BaseEntity
```

---

## 四、關鍵架構設計決策 (ADR)

### ADR-01：移除自訂 `UserContextProvider`，直接回歸 Spring Data 原生 `AuditorAware<String>`
- **背景**：先前版本曾在 JPA 模組內宣告 `UserContextProvider`（含 `getCurrentUserId`、`getCurrentUsername`、`getCurrentTenantId`）。
- **問題**：「當前使用者／多租戶上下文」屬於全局身份切面而非 JPA 職責；放在 `.jpa.` 套件會導致其他模組依賴方向倒置，且 JPA 審計實際僅需操作者名稱。
- **決策**：精簡移除 `UserContextProvider` 與 `UserContextProviderImpl`，在 `JpaSdkAutoConfiguration` 直接使用無參數 `@EnableJpaAuditing`（不寫死 `auditorAwareRef`）搭配 `@ConditionalOnMissingBean(AuditorAware.class)`，讓下游直接註冊任意名稱之 Spring 官方 `AuditorAware<String>` 即可無縫接管。

### ADR-02：`BaseEntity` 不加上 `@GeneratedValue` 與全域 `@Version`
- **無 `@GeneratedValue`**：配合 DDD 與 `blcpgt-infra-starter-id` 雪花發號器，聚合根於記憶體誕生時即具備主鍵，不依賴資料庫自增。
- **無全域 `@Version`**：Hibernate 6/7 對手動指派主鍵（`id != null`）且 `@Version == null` 的新建實體會嚴格判定為游離態（Detached）並拋出 `PropertyValueException`。因此 `BaseEntity` 僅提供普通資料庫欄位 `version` 保留版本追蹤能力，由真正需要樂觀鎖的具體業務實體按需自行標註 `@Version`。

---

## 五、單元測試涵蓋矩陣（共 6 項測試）

| 測試類別 | 測試數 | 驗證重點 |
| :--- | :---: | :--- |
| [JpaSdkAutoConfigurationTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-jpa/src/test/java/com/blcpgt/sdk/jpa/config/JpaSdkAutoConfigurationTest.java) | 4 | 預設裝配 `blcpgtAuditorAware` 讀取 `default-user`、空白設定值兜底回傳 `"SYSTEM"`、下游自訂任意名稱 `AuditorAware` 時自動讓位、`blcpgt.jpa.audit.enabled=false` 停用驗證。 |
| [JpaSdkPropertiesTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-jpa/src/test/java/com/blcpgt/sdk/jpa/config/JpaSdkPropertiesTest.java) | 1 | `blcpgt.jpa.*` 預設值與外部化屬性綁定驗證。 |
| [BaseEntityTest.java](../../../blcpgt-infra-sdk/blcpgt-infra-starter-jpa/src/test/java/com/blcpgt/sdk/jpa/infra/persistence/entity/BaseEntityTest.java) | 1 | `BaseEntity` 子類審計欄位讀寫、主鍵指派與版本欄位行為驗證。 |
