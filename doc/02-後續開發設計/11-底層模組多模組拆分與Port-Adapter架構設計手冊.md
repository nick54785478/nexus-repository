# 底層模組多模組拆分與 Port-Adapter 架構設計手冊

本文件為 `core-module` 升級為 **「Maven 多模組（Multi-Module）+ 自定義 Spring Boot Starter + Port-Adapter（六角架構）」** 的核心架構設計規格書，作為後續架構改造與模組落地的指導依據。

---

## 一、架構背景與設計目標

### 1. 現狀痛點（單體共用庫 Monolithic Library）
先前所有基礎建設（JPA、Kafka、Web、Validation 等）全部封裝在單一的 `core-module` 中。這會導致下游微服務面臨**依賴膨脹（Dependency Bloat）**與**技術強綁定**：
- **強制載入不需要的組件**：純快取或純排程服務不需要連接資料庫，卻被迫引入 Hibernate/JPA；不需要發布訊息的服務，也被迫載入 Kafka Client。
- **配置衝突風險**：微服務若未設定 `spring.datasource` 或 `spring.kafka`，常因 Spring Boot 自動裝配找不到連線參數而啟動失敗。
- **業務與技術強耦合**：業務代碼直接呼叫 `KafkaTemplate` 或特定資料庫類別，缺乏防腐層（Anti-Corruption Layer），未來技術棧抽換成本極高。

### 2. 升級目標
1. **按需引入（On-Demand Injection）**：微服務只需在 `pom.xml` 宣告自身需要的 Starter（如只引 JPA 或只引 Kafka）。
2. **依賴反轉與防腐（Port-Adapter）**：以 Port 定義純業務契約，Adapter 負責技術實現，Template 提供豐富的底層能力。
3. **版本統一治理（BOM 機制）**：提供 `core-bom`，下游服務引入子模組時無需個別維護版本號。
4. **CI/CD 自動化一體化**：維持現有 GitLab CI 流水線，一次執行即可將所有子模組有序打包發布至 Nexus 私庫。

---

## 二、總體架構與模組劃分 (Module Matrix)

整體架構劃分為 **1 個版本治理清單 (BOM) + 1 個純領域契約庫 (Common) + N 個專屬技術 Starter**：

```mermaid
flowchart TD
    subgraph RootProject ["infra-project (父工程)"]
        BOM["core-bom\n(版本統一管理清單)"]
        Common["core-common\n(純 Java 契約層 / Port 介面 / 通用 Model)"]
        StarterJPA["core-starter-jpa\n(JPA 審計 / BaseEntity / Repository)"]
        StarterKafka["core-starter-kafka\n(Kafka 事件發布 / Template / Adapter)"]
    end

    subgraph Microservices ["下游業務微服務 (按需引入)"]
        ServiceA["微服務 A (純資料庫)\n僅引入 core-starter-jpa"]
        ServiceB["微服務 B (純消息處理)\n僅引入 core-starter-kafka"]
        ServiceC["微服務 C (全功能微服務)\n引入 JPA + Kafka"]
    end

    BOM -.->|版本約束| Common
    BOM -.->|版本約束| StarterJPA
    BOM -.->|版本約束| StarterKafka

    StarterJPA -->|依賴| Common
    StarterKafka -->|依賴| Common

    ServiceA --> StarterJPA
    ServiceB --> StarterKafka
    ServiceC --> StarterJPA
    ServiceC --> StarterKafka
```

---

## 三、各子模組職責邊界與設計規範

### 1. `core-bom` (Bill of Materials 版本清單)
- **定位**：純 POM 專案，不含任何 Java 程式碼。
- **職責**：集中宣告所有內部子模組（`core-common`、`core-starter-jpa`、`core-starter-kafka`）的標準版本號。
- **價值**：下游微服務只需在 `<dependencyManagement>` 導入此 BOM，後續引入任何子模組皆**不需撰寫 `<version>`**。

---

### 2. `core-common` (領域契約與共通層)
- **定位**：所有模組的共同基底，**堅持「零外部技術依賴」與「100% Vanilla Java」**。
- **純粹性準則**：
  - 杜絕任何 Spring、Kafka、RabbitMQ 或 Hibernate 依賴。
  - **嚴格禁用 Lombok**：避免 JDK 大版本升級時字節碼修改帶來的相容性風險，同時對 Kotlin/Scala 等任何下游 JVM 語言達成 100% 零門檻引入。
- **目錄與職責**：
  ```text
  com.infra.common/
  ├── model/
  │   ├── DomainEvent.java             # 領域事件最高契約 (eventId, targetId, occurredAt)
  │   ├── BaseEvent.java               # 領域事件基類 (自動映射 targetId 為 Kafka Partition Key)
  │   ├── ApiResponse.java             # API 統一響應外殼 (code, message, traceId, timestamp, data)
  │   ├── EventEnvelope.java           # 跨服務事件傳輸封裝 (eventId, eventType, traceId, data)
  │   └── PageResult.java              # 通用分頁結果封裝
  ├── exception/
  │   ├── BaseException.java           # 系統基礎例外
  │   └── ErrorCode.java               # 共通錯誤代碼列舉
  └── port/                            # 【核心 Port 契約】
      ├── messaging/
      │   ├── DomainEventPublisherPort.java # 領域事件專用發布接口 (接收 BaseEvent)
      │   ├── MessagePublisherPort.java     # 通用常規訊息發布接口 (接收 Object)
      │   └── DelayQueuePublisherPort.java  # 延遲任務調度接口 (接收 DelayTaskEnvelope)
      └── audit/
          └── UserContextHolderPort.java # 當前操作者資訊取得介面 (遵循 N+Ver+Port)
  ```

---

### 3. `core-starter-jpa` (JPA 基礎設施 Starter)
- **定位**：提供開箱即用的關聯式資料庫存取與審計能力。
- **依賴**：依賴 `core-common` + `spring-boot-starter-data-jpa` + `h2/mysql`。
- **目錄與職責**：
  ```text
  com.infra.jpa/
  ├── entity/
  │   └── BaseEntity.java              # 基礎實體 (id, createdAt, updatedAt, version 樂觀鎖)
  ├── repository/
  │   └── BaseRepository.java          # 泛型 Repository (結合 JpaRepository + Specification)
  ├── config/
  │   └── JpaAuditAutoConfiguration.java # 自動裝配 JPA Auditing
  └── adapter/
      └── DefaultUserContextAdapter.java # 實作 UserContextHolderPort (對接 Security/Header)
  ```

---

### 4. `core-starter-kafka` (消息事件驅動 Starter)
- **定位**：提供高效能、具備自我修復與追蹤能力的消息發送與監聽基礎設施。
- **依賴**：依賴 `core-common` + `spring-kafka`。
- **目錄與職責**：
  ```text
  com.infra.kafka/
  ├── template/
  │   └── InfraKafkaTemplate.java      # 增強型發送模板 (非同步回呼日誌、重試、DLQ)
  ├── adapter/
  │   └── KafkaMessagePublisherAdapter.java # 【核心 Adapter】實作 MessagePublisherPort
  ├── consumer/
  │   └── BaseKafkaConsumer.java       # 通用監聽抽象基類 (反序列化、異常降級)
  └── config/
      └── KafkaAutoConfiguration.java  # 自動裝配與 Producer/Consumer 連線工廠
  ```

---

## 四、Port - Adapter - Template 融合模式實踐細節

### 1. 契約定義（位於 `core-common`）：
```java
package com.infra.common.port.messaging;

import com.infra.common.model.EventEnvelope;

/**
 * 領域消息發布 Port 契約
 * 業務微服務僅依賴此介面，達成與具體 MQ 技術解耦
 */
public interface MessagePublisherPort {
    void publish(String topic, String key, Object message);
    <T> void publish(String topic, EventEnvelope<T> envelope);
}
```

### 2. 配接器與模板實作（位於 `core-starter-kafka`）：
```java
package com.infra.kafka.adapter;

import com.infra.common.model.EventEnvelope;
import com.infra.common.port.messaging.MessagePublisherPort;
import com.infra.kafka.template.InfraKafkaTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnMissingBean(MessagePublisherPort.class)
public class KafkaMessagePublisherAdapter implements MessagePublisherPort {

    private final InfraKafkaTemplate kafkaTemplate; // 底層使用增強 Template

    @Override
    public void publish(String topic, String key, Object message) {
        kafkaTemplate.sendWithCallback(topic, key, message);
    }

    @Override
    public <T> void publish(String topic, EventEnvelope<T> envelope) {
        kafkaTemplate.sendWithCallback(topic, envelope.getEventId(), envelope);
    }
}
```

---

## 五、資源配置外置化與自動裝配規範 (Externalized Configuration)

底層模組架構的核心準則：**「所有外部連線資源（資料庫 URL、帳密、Kafka Broker 位址、Topic 名稱）絕對不由底層庫寫死，必須完全由引入端業務專案的 `application.yml` 或 `application.properties` 提供；底層庫僅負責定義 Config Properties、Bean 裝配條件與自動註冊。」**

### 1. 職責邊界與工作流程

```mermaid
flowchart LR
    subgraph Microservice ["引入端業務專案 (如 auth-service)"]
        YML["application.yml\n• spring.datasource.url\n• spring.kafka.bootstrap-servers\n• infra.kafka.default-topic"]
    end

    subgraph CoreStarter ["底層庫 (如 core-starter-kafka)"]
        Props["@ConfigurationProperties\n(定義可配置參數規格)"]
        AutoConfig["@AutoConfiguration\n(依條件裝配 Bean)"]
        Imports["AutoConfiguration.imports\n(自動裝配入口)"]
    end

    YML -->|環境變數/設定值傳入| Props
    Props --> AutoConfig
    Imports --> AutoConfig
    AutoConfig -->|產出可用 Bean 給微服務| Microservice
```

### 2. 底層庫具體實作規範

1. **禁止在 `src/main/resources` 打包具體連線的 `application.yml`**：
   - 避免底層庫的預設連線覆蓋業務端的多環境（Dev / SIT / Prod）配置。
   - 若底層庫自身需執行單元測試，設定檔應嚴格限制於 `src/test/resources/application.yml`。
2. **定義規範屬性類別 (`@ConfigurationProperties`)**：
   - 使用標準前綴（例如 `infra.kafka.*`、`infra.jpa.*`）封裝擴充屬性，並提供合理的預設開關。
3. **條件化裝配（Conditional Bean Wiring）**：
   - 使用 `@ConditionalOnClass`：確保引入端專案具備該驅動或依賴時才初始化。
   - 使用 `@ConditionalOnProperty`：支援業務端透過開關（如 `infra.kafka.enabled=false`）完全禁用某項底層能力。
   - 使用 `@ConditionalOnMissingBean`：保證業務端隨時能以自定義 Bean 覆蓋底層預設實現。
4. **標準自動裝配聲明 (Spring Boot 3/4 規範)**：
   - 在各 Starter 的 `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 檔案中宣告自動配置類別全名，使業務端無需額外加上 `@ComponentScan` 即可開箱即用。

---

## 六、下游業務微服務在 `pom.xml` 引用範例

業務微服務（如 `auth-service`、`iam-platform`）將享受最極致的依賴彈性：

### 1. 步驟 1：引入 BOM 統一對齊版本
```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.infra</groupId>
            <artifactId>core-bom</artifactId>
            <version>1.0.0-SNAPSHOT</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>
```

### 2. 步驟 2：按需引入子模組（無需標註 `<version>`）

#### 場景 A：標準 CRUD 服務（只需要 JPA）
```xml
<dependencies>
    <!-- 只引入 JPA，完全不載入 Kafka 依賴 -->
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-jpa</artifactId>
    </dependency>
</dependencies>
```

#### 場景 B：異步事件消費者/排程器（只需要 Kafka）
```xml
<dependencies>
    <!-- 只引入 Kafka，完全不載入 Hibernate/JPA 依賴 -->
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-kafka</artifactId>
    </dependency>
</dependencies>
```

#### 場景 C：核心電商/權限服務（兩者皆需要）
```xml
<dependencies>
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-jpa</artifactId>
    </dependency>
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-kafka</artifactId>
    </dependency>
</dependencies>
```

---

## 七、GitLab CI/CD 發布流程評估

在 Maven 多模組架構下，**現有的 GitLab CI 流水線完全不需要大幅改動**：

1. **反應堆反應建置（Maven Reactor）**：
   在父工程根目錄執行：
   ```bash
   mvn clean deploy --settings settings.xml -DskipTests
   ```
   Maven Reactor 會自動計算拓撲依賴順序，依序完成編譯與部署：
   - 1️⃣ `core-bom`
   - 2️⃣ `core-common`
   - 3️⃣ `core-starter-jpa`
   - 4️⃣ `core-starter-kafka`
2. **Nexus 產出成果**：
   Nexus 私庫的 `maven-snapshots` 倉庫中會同時生成這 4 個獨立的 GAV 座標包，供團隊成員任意組合使用。

---

## 八、後續落地開發階段規劃 (Roadmap)

| 階段 | 任務內容 | 產出檔案 |
| :---: | :--- | :--- |
| **Phase 1** | 建立父工程與版本治理清單 | `pom.xml (parent)`, `core-bom/pom.xml` |
| **Phase 2** | 抽出純 Java 契約與通訊層 | `core-common/` (`ApiResponse`, `EventEnvelope`, `DomainEventPublisherPort`, `DelayQueuePublisherPort`) |
| **Phase 3** | 建立專屬 JPA Starter | `core-starter-jpa/` (`BaseEntity`, `BaseRepository`, `JpaAudit`) |
| **Phase 4** | 建立專屬 Kafka Starter | `core-starter-kafka/` (`InfraKafkaTemplate`, `KafkaAdapter`) |
| **Phase 5** | 本地編譯驗證與 CI/CD 發布 | 驗證 Nexus 產出 4 大獨立製品並於下游微服務測試注入 |
