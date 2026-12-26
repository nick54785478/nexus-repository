# `blcpgt-infra-starter-jpa` (JPA 自動審計與基礎持久化切片 Starter)

`blcpgt-infra-starter-jpa` 是基於 **Spring Boot 4.2.0** 與 **Spring Data JPA / Hibernate 7** 打造的企業級關聯式資料庫持久化切片模組。它遵循 **六角架構（Ports and Adapters）** 與 **DDD（領域驅動設計）** 規範，為微服務提供全自動審計追蹤、雪花演算法分散式 ID 相容性以及標準化的持久化基底。

---

## 一、模組定位與核心職責

1. **切片架構隔離（Slice Architecture）**：
   本模組僅內聚關聯式資料庫持久化相關技術（Spring Data JPA, Jakarta Persistence, Hibernate），與訊息佇列（Kafka / RabbitMQ）徹底解耦。
2. **全自動審計追蹤（Auditing Mechanism）**：
   透過 `AuditingEntityListener` 自動維護資料建立時間 (`created_at`)、修改時間 (`updated_at`)、建立者 (`created_by`) 與修改者 (`updated_by`)，開發者無需在業務程式碼中手動賦值。
3. **分散式雪花 ID 相容（Snowflake ID Ready）**：
   基底實體 `BaseEntity` 的主鍵 `id` 專為分散式雪花算法設計，**嚴格不使用 `@GeneratedValue`**，確保聚合根在應用層預先指派 ID 後可無縫寫入。
4. **回歸原生 Spring Data `AuditorAware<String>`（零多餘包裝）**：
   預設自動註冊 `blcpgtAuditorAware` 回傳 `blcpgt.jpa.audit.default-user`（預設 `SYSTEM`）；下游微服務要接真實登入者（Spring Security / JWT / Gateway Header）時，只需直接註冊任意名稱之 Spring 原生 `AuditorAware<String>` Bean 即可自動接管，無須學習額外自訂介面。

---

## 二、下游微服務如何引入 (Maven GAV)

在業務微服務的 `pom.xml` 中引入依賴：

```xml
<dependencies>
    <!-- 引入 JPA 自動審計與持久化基礎 Starter -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-jpa</artifactId>
    </dependency>

    <!-- 下游需依據實際環境提供 JDBC Driver (例如 MySQL 或本地測試用的 H2) -->
    <dependency>
        <groupId>com.mysql</groupId>
        <artifactId>mysql-connector-j</artifactId>
        <scope>runtime</scope>
    </dependency>
</dependencies>
```

> **提示**：若下游專案已在 `<dependencyManagement>` 引入 `blcpgt-infra-bom`，此處無須填寫 `<version>`。

---

## 三、外部化配置規範 (`application.yml`)

下游微服務在自身設定檔中配置資料來源與 JPA 行為，並可自訂審計切換開關：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/demo_db?useUnicode=true&characterEncoding=utf-8&useSSL=false&serverTimezone=Asia/Taipei
    username: root
    password: rootpassword
    driver-class-name: com.mysql.cj.jdbc.Driver

  jpa:
    hibernate:
      ddl-auto: update
    show-sql: true
    properties:
      hibernate:
        format_sql: true

# infra JPA Starter 專屬自訂配置
blcpgt:
  jpa:
    audit:
      enabled: true            # 是否啟用自動審計機制 (預設: true)
      default-user: "SYSTEM"   # 當使用者上下文為空時的預設審計帳號 (預設: SYSTEM)
```

---

## 四、實體定義規範 (`BaseEntity`)

所有下游微服務的 JPA ORM 實體，建議統一繼承 `BaseEntity`：

```java
package com.infra.demo.infrastructure.persistence.task.entity;

import com.blcpgt.sdk.jpa.infra.persistence.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "demo_task")
public class TaskJpaEntity extends BaseEntity {

    @Column(name = "task_no", nullable = false, unique = true, length = 64)
    private String taskNo;

    @Column(name = "title", nullable = false, length = 128)
    private String title;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    public TaskJpaEntity(Long id, String taskNo, String title, String status) {
        this.setId(id); // 手動指派由 SequenceGenerator 產出的分散式雪花 ID
        this.taskNo = taskNo;
        this.title = title;
        this.status = status;
    }
}
```

### 內建審計欄位清單：
| 欄位名稱 | 型別 | 說明 | 自動維護規則 |
| --- | --- | --- | --- |
| `id` | `Long` | 實體唯一主鍵 (雪花算法 ID) | 業務層預先賦值，不使用 `@GeneratedValue` |
| `created_at` | `LocalDateTime` | 建立時間戳記 | 由 JPA `@CreatedDate` 首次寫入，後續不可更新 |
| `updated_at` | `LocalDateTime` | 最後修改時間戳記 | 由 JPA `@LastModifiedDate` 每次更新時自動更新 |
| `created_by` | `String` | 建立者識別 | 由 `AuditorAware` 結合上下文注入，後續不可更新 |
| `updated_by` | `String` | 最後修改者識別 | 由 `AuditorAware` 結合上下文在每次更新時注入 |
| `version` | `Integer` | 業務版本保留欄位 | 普通資料庫欄位，預設不啟用 JPA 樂觀鎖攔截 |

---

## 五、重要架構決策說明：分散式雪花 ID 與樂觀鎖 (@Version)

### 1. 為什麼 `BaseEntity` 不加上 `@GeneratedValue`？
在 DDD（領域驅動設計）架構下，聚合根主鍵由應用層預先透過發號器（雪花演算法）產出，這有助於：
- 聚合根建立時即具備身分識別，能在持久化前安全發布帶有實體 ID 的領域事件。
- 徹底消除資料庫端 auto-increment 的單點瓶頸與跨分庫分表的主鍵衝突。

### 2. 為什麼 `BaseEntity` 不加上 `@Version` 樂觀鎖註解？
在 Hibernate 6/7（Spring Boot 3.x / 4.x）中，實體生命週期檢查邏輯（`AbstractEntityPersister.isTransient()`）十分嚴苛：
- 當一個實體宣告了 `@Version` 時，新建實體的版本欄位初始值為 `null`。
- 如果該實體同時具備手動指派的 ID（雪花 ID `id != null`），Hibernate 會判斷「具有主鍵值但版本為 null 的物件為損壞的 Detached（游離態）物件」，進而在呼叫 `save()` 時拒絕寫入並硬編碼拋出以下異常：
  ```text
  org.hibernate.PropertyValueException: Detached entity with generated id '...' has an uninitialized version value 'null' for entity ...version
  ```
- 因此，`BaseEntity` **不全域綁死 `@Version` 註解**，以確保雪花 ID 實體能夠直接且乾淨地透過 `repository.save()` 進行持久化。

### 3. 下游業務若需要樂觀鎖該如何處理？
若特定業務場景（如電商庫存扣減、錢包餘額、高頻狀態機變更）確實需要樂觀鎖防護，建議由**該業務實體類別自行按需宣告**：
```java
@Entity
@Table(name = "order_inventory")
public class InventoryJpaEntity extends BaseEntity {

    // 業務實體單獨宣告樂觀鎖
    @Version
    @Column(name = "version")
    private Integer version;
}
```
並在對應的資料庫設計與業務生命週期中予以管理。
