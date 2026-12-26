# DevOps 中間件、CI/CD 與 Java 底層架構技術文件庫

本文件庫完整收錄專案中從 **DevOps 基礎設施維運**、**GitLab CI/CD 自動化流程** 到 **Java 底層架構與多模組開發設計** 的所有技術規格手冊。

---

## 📁 目錄結構總覽

```text
doc/
├── README.md                                         # 本索引導覽文件
├── BACKLOG.md                                        # 技術儲備與後續開發待辦清單 (AMQP 1.0 / Blob / Excel / PDF)
│
├── 01-基礎設施架構/                                  # 【分類一】維運、容器網路、憑證與 CI/CD
│   ├── 01-GitLab-管理與初始化.md
│   ├── 02-SonarQube-建置與重置.md
│   ├── 03-Nexus-私庫建置與權限配置.md
│   ├── 04-GitLab-Runner-註冊與容器網路綁定.md
│   ├── 05-SonarQube-Token與GitLab變數配置.md
│   ├── 06-GitLab-CI-Pipeline配置與踩坑彙總.md
│   ├── 08-建立dev分支並設為預設分支操作指南.md
│   ├── 09-GitLab-CI執行全流程與預期結果驗證手冊.md
│   ├── 10-GitLab-CI的Tag機制與版本發布策略指引.md
│   └── 14-代碼推送GitLab至Nexus製品庫查驗與排查指引手冊.md
│
├── 02-後續開發設計/                                  # 【分類二】個人 SDK 規範、依賴詳解與演進藍圖
│   ├── 07-POM與GitLab-CI整合配置規範手冊.md
│   ├── 13-各子模組工程規範與依賴清單詳解.md
│   ├── 15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md
│   └── 16-個人SDK架構演進設計_從Port-Adapter轉型標準Interface-Impl實踐手冊.md
│
└── 03-子模組設計/                                    # 【分類三】各 SDK 子模組深度架構介紹與接入指南
    ├── id/
    │   ├── blcpgt-infra-starter-id-子模組介紹與設計手冊.md
    │   ├── blcpgt-infra-starter-id-配置與使用手冊.md
    │   └── blcpgt-infra-starter-id-雙發號體系深度設計手冊.md
    ├── jpa/
    │   ├── blcpgt-infra-starter-jpa-子模組介紹與設計手冊.md
    │   └── blcpgt-infra-starter-jpa-配置與使用手冊.md
    ├── kafka/
    │   ├── blcpgt-infra-starter-kafka-子模組介紹與設計手冊.md
    │   └── blcpgt-infra-starter-kafka-配置與使用手冊.md
    ├── rabbitmq/
    │   ├── blcpgt-infra-starter-rabbitmq-子模組介紹與設計手冊.md
    │   ├── blcpgt-infra-starter-rabbitmq-配置與使用手冊.md
    │   └── blcpgt-infra-starter-rabbitmq-雙協議架構與設計手冊.md
    ├── redis/
    │   ├── blcpgt-infra-starter-redis-架構與規格設計手冊.md
    │   └── blcpgt-infra-starter-redis-配置與使用手冊.md
    └── web/
        └── blcpgt-infra-starter-web-子模組介紹與使用手冊.md
```

---

## 一、分類目錄：【01-基礎設施架構】

> **目錄路徑**：[doc/01-基礎設施架構](./01-基礎設施架構/)  
> **核心定位**：專注於中台基礎服務容器化、Docker 網路連通、GitLab CI/CD 流水線配置、安全憑證與故障排除。

| 編號 | 文件名稱 | 核心主題說明 |
| :---: | :--- | :--- |
| **01** | [01-GitLab-管理與初始化.md](./01-基礎設施架構/01-GitLab-管理與初始化.md) | GitLab 首次啟動初始密碼取得，以及忘記密碼時透過 Rails Console 強制重設 root 密碼手冊。 |
| **02** | [02-SonarQube-建置與重置.md](./01-基礎設施架構/02-SonarQube-建置與重置.md) | SonarQube 預設管理者帳密，以及資料庫中斷損毀時的本地 Volume 強制重置修復指南。 |
| **03** | [03-Nexus-私庫建置與權限配置.md](./01-基礎設施架構/03-Nexus-私庫建置與權限配置.md) | Nexus 3 倉庫分類（Releases/Snapshots/Public）、最小權限 `ci-deployer` 帳號建立與內外網端點映射。 |
| **04** | [04-GitLab-Runner-註冊與容器網路綁定.md](./01-基礎設施架構/04-GitLab-Runner-註冊與容器網路綁定.md) | Runner 註冊、`infra_devops_net` 容器網路綁定、`clone_url` 配置與本地 Maven 快取掛載。 |
| **05** | [05-SonarQube-Token與GitLab變數配置.md](./01-基礎設施架構/05-SonarQube-Token與GitLab變數配置.md) | SonarQube 全域掃描 Token 產生、GitLab Group/Project CI/CD 變數矩陣（**取消 Protect** 關鍵原則）。 |
| **06** | [06-GitLab-CI-Pipeline配置與踩坑彙總.md](./01-基礎設施架構/06-GitLab-CI-Pipeline配置與踩坑彙總.md) | 流水線階段階梯設計、分支觸發條件，以及包含網路解析失敗等**六大排查踩坑對照表**。 |
| **08** | [08-建立dev分支並設為預設分支操作指南.md](./01-基礎設施架構/08-建立dev分支並設為預設分支操作指南.md) | 本機建立 `dev` 分支、推送到 GitLab 遠端倉庫並在 Web 介面設定為 Default Branch 的標準操作。 |
| **09** | [09-GitLab-CI執行全流程與預期結果驗證手冊.md](./01-基礎設施架構/09-GitLab-CI執行全流程與預期結果驗證手冊.md) | 流水線各階段控制台日誌範例，以及在 GitLab、SonarQube 與 Nexus 三大系統的最終預期驗證標準。 |
| **10** | [10-GitLab-CI的Tag機制與版本發布策略指引.md](./01-基礎設施架構/10-GitLab-CI的Tag機制與版本發布策略指引.md) | Git Tag 版本發布策略（快照 vs 正式發布）與 GitLab Runner 免寫標籤調度機制的深度解析。 |
| **14** | [14-代碼推送GitLab至Nexus製品庫查驗與排查指引手冊.md](./01-基礎設施架構/14-代碼推送GitLab至Nexus製品庫查驗與排查指引手冊.md) | 本地多模組代碼推送至 GitLab、自動觸發 CI/CD 發布至 Nexus 3 之全流程操作、Web 控制台 6 大製品查驗與排查指南。 |

---

## 二、分類目錄：【02-後續開發設計】

> **目錄路徑**：[doc/02-後續開發設計](./02-後續開發設計/)  
> **核心定位**：專注於 Java 底層程式碼規範、POM 打包原則、依賴解耦（Port-Adapter）、版本治理（BOM）與自定義 Starters 的後續開發規格。

| 編號 | 文件名稱 | 核心主題說明 |
| :---: | :--- | :--- |
| **07** | [07-POM與GitLab-CI整合配置規範手冊.md](./02-後續開發設計/07-POM與GitLab-CI整合配置規範手冊.md) | `blcpgt-infra-sdk` `pom.xml` 打包原則（Library JAR vs Fat JAR）、`AutoConfiguration.imports` 自動裝配機制與 GitLab CI/CD 整合規範。 |
| **13** | [13-各子模組工程規範與依賴清單詳解.md](./02-後續開發設計/13-各子模組工程規範與依賴清單詳解.md) | **【現行 SDK 工程詳解】** `blcpgt-infra-sdk` 7 大獨立子模組（BOM、Core、JPA、Kafka、RabbitMQ、ID、Web）之實際 POM 定義、零耦合依賴邊界、雙 EDA 選型對照與套件結構清單。 |
| **15** | [15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md](./02-後續開發設計/15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md) | **【下游引進實戰手冊】** 下游微服務自 Nexus `maven-public` 引入 `blcpgt-infra-bom` 與獨立切片之 IDEA `settings.xml` Override、SNAPSHOT 開啟技巧與 401 避坑指南。 |
| **16** | [16-個人SDK架構演進設計_從Port-Adapter轉型標準Interface-Impl實踐手冊.md](./02-後續開發設計/16-個人SDK架構演進設計_從Port-Adapter轉型標準Interface-Impl實踐手冊.md) | **【個人 SDK 演進規格書】** 正式定案精簡六角形 SDK 範本（`iface / application / infra / config`），完整記錄 4 大現有 Starter 與未來 Backlog（Blob/Excel/PDF）之分層與落地檢核。 |

---

## 三、分類目錄：【03-子模組設計】

> **目錄路徑**：[doc/03-子模組設計](./03-子模組設計/)  
> **核心定位**：針對各個獨立 SDK 子模組提供深度架構解析、內部元件與時序圖、關鍵設計決策（ADR）、下游接入實戰範例與單元測試矩陣。

| 子模組 | 文件名稱 | 核心主題說明 |
| :---: | :--- | :--- |
| **ID** | [blcpgt-infra-starter-id-子模組介紹與設計手冊.md](./03-子模組設計/id/blcpgt-infra-starter-id-子模組介紹與設計手冊.md) | **【架構設計手冊】** 雙發號體系分工（Snowflake 64-bit vs DB 悲觀鎖跨日歸零流水號）、可選 JPA 隔離、`SharedEntityManagerCreator` ADR 決策與 14 項測試矩陣。 |
| **ID** | [blcpgt-infra-starter-id-配置與使用手冊.md](./03-子模組設計/id/blcpgt-infra-starter-id-配置與使用手冊.md) | **【配置與使用手冊】** Step-by-Step 實戰接入：`pom.xml`、`blcpgt.id.*` 全屬性表、`infra_sequence` 建表 DDL、雙發號呼叫範本、單元測試與 FAQ 避坑指南。 |
| **ID** | [blcpgt-infra-starter-id-雙發號體系深度設計手冊.md](./03-子模組設計/id/blcpgt-infra-starter-id-雙發號體系深度設計手冊.md) | **【雙發號專題手冊】** 深度剖析 Snowflake 64-bit 位元佈局、MAC/PID 指紋推算與 NTP 時鐘回撥防禦，對比 DB 行級悲觀鎖 (`PESSIMISTIC_WRITE` + `REQUIRES_NEW`) 跨日歸零原理與雙鍵黃金搭配模式。 |
| **JPA** | [blcpgt-infra-starter-jpa-子模組介紹與設計手冊.md](./03-子模組設計/jpa/blcpgt-infra-starter-jpa-子模組介紹與設計手冊.md) | **【架構設計手冊】** 精簡持久化基底結構、回歸原生 `AuditorAware` 與不強制 `@Version` 之 ADR 設計決策與 6 項測試矩陣。 |
| **JPA** | [blcpgt-infra-starter-jpa-配置與使用手冊.md](./03-子模組設計/jpa/blcpgt-infra-starter-jpa-配置與使用手冊.md) | **【配置與使用手冊】** Step-by-Step 實戰接入：`pom.xml`、`blcpgt.jpa.*` 屬性表、`BaseEntity` 繼承、`BaseRepository` + CQRS Direct DB Projection、自訂原生 `AuditorAware` 接入認證與 FAQ。 |
| **Kafka** | [blcpgt-infra-starter-kafka-子模組介紹與設計手冊.md](./03-子模組設計/kafka/blcpgt-infra-starter-kafka-子模組介紹與設計手冊.md) | **【架構設計手冊】** 精簡六角形分層解析、`EventMessage` Record 與 `core.BaseEvent`、`KafkaMessagePublisherImpl`（Jackson 3 + MDC）、`BaseEventHandler`（內建 `@KafkaListener` SpEL + 冪等預留）、ADR 與 16 項測試矩陣。 |
| **Kafka** | [blcpgt-infra-starter-kafka-配置與使用手冊.md](./03-子模組設計/kafka/blcpgt-infra-starter-kafka-配置與使用手冊.md) | **【配置與使用手冊】** 面向下游微服務開發者的 Step-by-Step 實戰手冊：Maven 引入、`application.yml` 配置、純淨事件定義、生產端 4 種發布 API、消費端零樣板繼承、冪等／DLQ 擴充、單元測試範本與 FAQ 避坑指南。 |
| **RabbitMQ** | [blcpgt-infra-starter-rabbitmq-子模組介紹與設計手冊.md](./03-子模組設計/rabbitmq/blcpgt-infra-starter-rabbitmq-子模組介紹與設計手冊.md) | **【架構設計手冊】** 精簡六角形分層與 `amqp091/`・`amqp10/` 結構解析、依賴邊界、`BaseEventListener` 執行時序、四大 ADR 決策（Jackson 3 裝配順序、`RabbitListenerConfigurer`、毒丸防護）與 31 項測試矩陣。 |
| **RabbitMQ** | [blcpgt-infra-starter-rabbitmq-配置與使用手冊.md](./03-子模組設計/rabbitmq/blcpgt-infra-starter-rabbitmq-配置與使用手冊.md) | **【配置與使用手冊】** 面向下游微服務開發者的 Step-by-Step 實戰手冊：Maven 引入、`blcpgt.rabbitmq.*` 全屬性表、`DelayQueueTopology` 一行建拓撲、延遲／即時發布、`BaseEventListener` 零樣板消費與冪等、AMQP 1.0 三步升級、單元測試範本與 FAQ 避坑指南。 |
| **RabbitMQ** | [blcpgt-infra-starter-rabbitmq-雙協議架構與設計手冊.md](./03-子模組設計/rabbitmq/blcpgt-infra-starter-rabbitmq-雙協議架構與設計手冊.md) | **【雙協議專題手冊】** 深度對比 AMQP 0.9.1 vs AMQP 1.0 協議本質、兩者在模組內的角色定位、同步與非同步發布流程差異與協議切換指南。 |
| **Redis** | [blcpgt-infra-starter-redis-架構與規格設計手冊.md](./03-子模組設計/redis/blcpgt-infra-starter-redis-架構與規格設計手冊.md) | **【架構設計手冊】** 路線 B（Redisson 4.3.1 + Jackson 3 純 JSON）架構解析：嚴格零跨切片耦合邊界、`DistributedLockOperator` / `CacheOperator` / `IdempotencyStore` / `RateLimiter` 四大 Port 契約、單飛時序圖與 18 項測試矩陣。 |
| **Redis** | [blcpgt-infra-starter-redis-配置與使用手冊.md](./03-子模組設計/redis/blcpgt-infra-starter-redis-配置與使用手冊.md) | **【配置與使用手冊】** Step-by-Step 實戰接入：`pom.xml`、`blcpgt.redis.*` 配置、Watchdog／公平鎖、防雪崩／穿透／擊穿快取、零耦合對接 MQ 冪等去重、令牌桶限流與 FAQ。 |
| **Web** | [blcpgt-infra-starter-web-子模組介紹與使用手冊.md](./03-子模組設計/web/blcpgt-infra-starter-web-子模組介紹與使用手冊.md) | **【Web 橫切切片手冊】** 說明為何將 `TraceIdFilter` 與 `GlobalExceptionHandler` 獨立為 Web Starter 而不汙染純 Java `core`、HTTP $\rightarrow$ MQ 全鏈路追蹤時序圖、`blcpgt.web.*` 配置開關與 7 項測試矩陣。 |

---

## 四、技術儲備與待辦規劃：【BACKLOG】

- [BACKLOG.md](./BACKLOG.md)：彙整後續待擴充切片與架構演進項目，包含 **通用 AMQP 1.0 獨立切片 (`blcpgt-infra-starter-amqp`)**、跨 MQ 事件契約與冪等套件、`blob`、`excel` 與 `pdf` 技術儲備規劃。
