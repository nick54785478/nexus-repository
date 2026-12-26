# `blcpgt-infra-sdk` (個人微服務基礎設施多模組 SDK)

本專案為個人微服務生態打造的 **Spring Boot 4.2.0 + Java 21** 基礎設施 SDK，專為透過 **GitLab CI/CD** 建置並發布至 **Nexus 3 私有製品庫** 而設計。

---

## 一、核心設計原則

1. **獨立切片、精簡六角形分層**：每個 `blcpgt-infra-starter-*` 模組各自採**精簡六角形 SDK 範本**（`iface` / `application/port` / `application/contract` / `infra/adapter` / `infra/persistence` / `config`，零多餘轉發層），需要什麼能力就引入哪個模組，杜絕依賴膨脹與介面污染。
2. **`blcpgt-infra-core` 回歸純粹共用基座**：100% Pure Java 21（零 Spring、零 JPA、零 Lombok），僅保留跨所有專案的通用模型（`ApiResponse`、`PageDataGottenResult`、`BaseEvent`）、追蹤常數（`TraceConstants`）與異常（`BaseException`、`CommonErrorCode`）。
3. **面向介面與可覆蓋性**：所有自動裝配 Bean 皆搭配 `@ConditionalOnMissingBean`，下游微服務依賴介面編程，遇客製化需求可直接註冊自訂 Bean 覆蓋預設實作。

---

## 二、子模組結構

```text
blcpgt-infra-sdk/
├── pom.xml                                    # 聚合父 POM (com.blcpgt.sdk:blcpgt-infra-sdk)
├── settings.xml                               # Nexus 倉庫認證與 Mirror 配置
├── .gitlab-ci.yml                             # GitLab CI/CD 三階段流水線 (test -> quality -> deploy)
├── blcpgt-infra-bom/                                 # 版本治理中心 (BOM)
├── blcpgt-infra-core/                                # 跨服務共用純 Java 核心基座
├── blcpgt-infra-starter-id/                          # 獨立切片：雪花 ID + DB 悲觀鎖流水號 (application.port.{IdGenerator,SequenceGenerator})
├── blcpgt-infra-starter-jpa/                         # 獨立切片：JPA 自動審計與基礎倉儲 (原生 AuditorAware / infra.persistence.{entity.BaseEntity,repository.BaseRepository})
├── blcpgt-infra-starter-kafka/                       # 獨立切片：Kafka 事件發布與消費基底 (iface.BaseEventHandler / application.port.KafkaMessagePublisher / application.contract.EventMessage，共用 core.BaseEvent)
├── blcpgt-infra-starter-rabbitmq/                    # 獨立切片：RabbitMQ 延遲調度與消費基底 (iface.BaseEventListener / application.port.RabbitDelayPublisher / application.contract.DelayTaskEnvelope，共用 core.BaseEvent)
├── blcpgt-infra-starter-web/                         # 獨立切片：Web MVC 橫切能力 (infra.filter.TraceIdFilter / infra.advice.GlobalExceptionHandler，共用 core.TraceConstants)
└── blcpgt-infra-starter-redis/                       # 獨立切片：Redis 鎖/快取/冪等/限流 (Redisson 4.3.1 + Jackson 3，除 core 外零跨切片耦合)
```

---

## 三、本機建置與發布至 Nexus 私庫

```bash
# 執行全模組單元測試並安裝至本地倉庫
mvn clean install

# 發布至 Nexus 私有製品庫 (自動讀取環境變數 NEXUS_USER / NEXUS_PASSWORD)
mvn clean deploy --settings settings.xml -DskipTests
```

---

## 四、下游微服務引入方式

```xml
<!-- 1. 引入 BOM 統一管理版本 -->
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

<!-- 2. 按需個別引入所需切片 -->
<dependencies>
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-kafka</artifactId>
    </dependency>
</dependencies>
```
