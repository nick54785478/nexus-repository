# `blcpgt-infra-starter-jpa` 配置與使用手冊 (Quick Start & User Guide)

> **適用對象**：引入 `blcpgt-infra-starter-jpa` 的下游業務微服務開發者  
> **環境需求**：Java 21 ｜ Spring Boot 4.2.0 ｜ MySQL 8 / PostgreSQL / H2  
> **延伸閱讀**：若需了解內部結構、為何回歸原生 `AuditorAware` 與為何不強制 `@Version` 之設計決策（ADR），請參閱 [blcpgt-infra-starter-jpa-子模組介紹與設計手冊.md](./blcpgt-infra-starter-jpa-子模組介紹與設計手冊.md)。

---

## Step 1：引入 Maven 依賴 (`pom.xml`)

透過 `blcpgt-infra-bom` 統一鎖定版本後，引入 `blcpgt-infra-starter-jpa` 即可開箱啟用 Spring Data JPA 與自動審計：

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

<!-- 2. 引入 JPA 獨立切片（已內含 spring-boot-starter-data-jpa，並以 runtime 附帶 MySQL/H2 驅動） -->
<dependencies>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-jpa</artifactId>
    </dependency>
</dependencies>
```

---

## Step 2：配置 `application.yml`

下游微服務自行維護資料來源與 Hibernate 行為，並按需調整 `blcpgt.jpa.*`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/order_db?useUnicode=true&characterEncoding=utf-8&useSSL=false&serverTimezone=Asia/Taipei
    username: ${DB_USER:root}
    password: ${DB_PASS:password}
    driver-class-name: com.mysql.cj.jdbc.Driver

  jpa:
    hibernate:
      ddl-auto: validate   # 正式環境建議 validate；本地 H2 開發測試可用 create / update
    show-sql: false
    open-in-view: false    # 推薦關閉 OSIV，避免 Controller 層意外觸發 Lazy Loading

# JPA SDK 外部化配置（以下皆為預設值，無特殊需求可省略）
blcpgt:
  jpa:
    enabled: true
    audit:
      enabled: true          # 是否啟用 Spring Data JPA 自動審計 (預設: true)
      default-user: SYSTEM   # 未自訂 AuditorAware Bean 時填入之預設操作者 (預設: SYSTEM)
```

### `blcpgt.jpa.*` 配置屬性對照表

| 配置鍵 | 型別 | 預設值 | 說明 |
| :--- | :---: | :---: | :--- |
| `blcpgt.jpa.enabled` | `boolean` | `true` | JPA SDK 配置總開關。 |
| `blcpgt.jpa.audit.enabled` | `boolean` | `true` | 設為 `false` 時停用 `@EnableJpaAuditing` 與預設 `blcpgtAuditorAware`。 |
| `blcpgt.jpa.audit.default-user` | `String` | `SYSTEM` | 無自訂 `AuditorAware` 時預設填入 `created_by` / `updated_by` 之帳號（空白時自動兜底為 `SYSTEM`）。 |

---

## Step 3：定義 ORM 實體（繼承 `BaseEntity`）

ORM 實體統一置於基礎設施層（`infrastructure/persistence/<aggregate>/entity/`），繼承 `BaseEntity` 即可自動取得 6 個標準欄位：

```java
package com.mybiz.order.infrastructure.persistence.order.entity;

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
@Table(name = "biz_order")
public class OrderJpaEntity extends BaseEntity {

    @Column(name = "order_no", nullable = false, unique = true, length = 64)
    private String orderNo;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    public OrderJpaEntity(Long id, String orderNo, String status, Integer version) {
        this.setId(id);           // 由應用層 IdGenerator 預先指派 64-bit 雪花主鍵
        this.orderNo = orderNo;
        this.status = status;
        this.setVersion(version); // 同步領域聚合根版本號
    }
}
```

### `BaseEntity` 內建欄位一覽

| 欄位名稱 | Java 型別 | 維護方式 |
| :--- | :--- | :--- |
| `id` | `Long` | 業務應用層預先指派雪花主鍵（`updatable = false`，不使用 `@GeneratedValue`） |
| `created_at` | `LocalDateTime` | `@CreatedDate` 首次持久化自動寫入（`updatable = false`） |
| `updated_at` | `LocalDateTime` | `@LastModifiedDate` 每次更新自動刷新 |
| `created_by` | `String` | `@CreatedBy` 透過 `AuditorAware<String>` 首次寫入（`updatable = false`） |
| `updated_by` | `String` | `@LastModifiedBy` 透過 `AuditorAware<String>` 每次更新自動刷新 |
| `version` | `Integer` | 普通版本欄位（不強制掛載 `@Version`，需要樂觀鎖之特定實體可自行宣告） |

---

## Step 4：定義 Repository（繼承 `BaseRepository`）與 CQRS Direct DB Projection

```java
package com.mybiz.order.infrastructure.persistence.order.repository;

import com.blcpgt.sdk.jpa.infra.persistence.repository.BaseRepository;
import com.mybiz.order.application.view.OrderGottenView;
import com.mybiz.order.infrastructure.persistence.order.entity.OrderJpaEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OrderJpaRepository extends BaseRepository<OrderJpaEntity, Long> {

    /**
     * CQRS 讀端 Direct DB Projection：直接以 JPQL Constructor Expression 投影至不可變 Record，繞過聚合根組裝
     */
    @Query("""
            SELECT new com.mybiz.order.application.view.OrderGottenView(
                o.id, o.orderNo, o.status, o.version, o.createdAt, o.updatedAt
            )
            FROM OrderJpaEntity o
            WHERE o.id = :id
            """)
    Optional<OrderGottenView> findProjectedById(@Param("id") Long id);
}
```

---

## Step 5：接入真實登入者審計（自訂原生 `AuditorAware<String>`）

若服務已接入 Spring Security、JWT 或 API Gateway 標頭，只要在 `config/` 註冊任意名稱的 `AuditorAware<String>` Bean，SDK 預設的 `blcpgtAuditorAware` 就會自動讓位：

```java
package com.mybiz.order.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

@Configuration
public class JpaAuditConfig {

    @Bean
    public AuditorAware<String> securityAuditorAware() {
        return () -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
                return Optional.of("SYSTEM");
            }
            return Optional.ofNullable(auth.getName());
        };
    }
}
```

---

## Step 6：常見問題與避坑指南 (FAQ)

| 常見現象 | 原因說明 | 建議解法 |
| :--- | :--- | :--- |
| **`created_at` / `created_by` 儲存後為 `null`** | 實體未繼承 `BaseEntity`（缺少 `@EntityListeners(AuditingEntityListener.class)`），或被設了 `blcpgt.jpa.audit.enabled=false`。 | 確認實體繼承 `BaseEntity` 且 `blcpgt.jpa.audit.enabled` 為 `true`（預設）。 |
| **新建實體呼叫 `save()` 先多打一次 `SELECT`** | 雪花 ID 為手動指派（`id != null`），Spring Data JPA `SimpleJpaRepository.isNew()` 預設判定 `id != null` 為既有資料而改走 `merge()`。 | 若對高頻寫入效能極度敏感，可在該實體實作 Spring Data `Persistable<Long>` 搭配 `@Transient boolean isNew` 控制直走 `persist()`。 |
| **自訂 `AuditorAware` Bean 沒有生效** | 檢查是否重複註冊了兩個 `AuditorAware` Bean 或方法回傳型別寫錯。 | 確保容器中僅有一個自訂 `AuditorAware<String>` Bean；SDK 預設 `blcpgtAuditorAware` 具 `@ConditionalOnMissingBean(AuditorAware.class)` 會自動讓位。 |
| **特定高併發實體需要樂觀鎖** | `BaseEntity` 故意不強制掛載 `@Version` 以相容雪花 ID。 | 在該特定實體類別自行加上 `@Version` 並於新建時初始化版本號（如 `0`），或於領域聚合根搭配條件更新（`WHERE id = ? AND version = ?`）管控。 |
