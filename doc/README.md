# DevOps 中間件、CI/CD 與 Java 底層架構技術文件庫

本文件庫完整收錄專案中從 **DevOps 基礎設施維運**、**GitLab CI/CD 自動化流程** 到 **Java 底層架構與多模組開發設計** 的所有技術規格手冊。

---

## 📁 目錄結構總覽

```text
doc/
├── README.md                                         # 本索引導覽文件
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
└── 02-後續開發設計/                                  # 【分類二】底層架構、多模組拆分與設計規範
    ├── 07-POM與GitLab-CI整合配置規範手冊.md
    ├── 11-底層模組多模組拆分與Port-Adapter架構設計手冊.md
    ├── 12-雙EDA架構設計規格_Kafka與RabbitMQ語義化Port-Adapter實踐手冊.md
    ├── 13-各子模組工程規範與依賴清單詳解.md
    └── 15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md
```

---

## 一、分類目錄：【01-基礎設施架構】

> **目錄路徑**：[doc/01-基礎設施架構](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構)  
> **核心定位**：專注於中台基礎服務容器化、Docker 網路連通、GitLab CI/CD 流水線配置、安全憑證與故障排除。

| 編號 | 文件名稱 | 核心主題說明 |
| :---: | :--- | :--- |
| **01** | [01-GitLab-管理與初始化.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/01-GitLab-管理與初始化.md) | GitLab 首次啟動初始密碼取得，以及忘記密碼時透過 Rails Console 強制重設 root 密碼手冊。 |
| **02** | [02-SonarQube-建置與重置.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/02-SonarQube-建置與重置.md) | SonarQube 預設管理者帳密，以及資料庫中斷損毀時的本地 Volume 強制重置修復指南。 |
| **03** | [03-Nexus-私庫建置與權限配置.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/03-Nexus-私庫建置與權限配置.md) | Nexus 3 倉庫分類（Releases/Snapshots/Public）、最小權限 `ci-deployer` 帳號建立與內外網端點映射。 |
| **04** | [04-GitLab-Runner-註冊與容器網路綁定.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/04-GitLab-Runner-註冊與容器網路綁定.md) | Runner 註冊、`infra_devops_net` 容器網路綁定、`clone_url` 配置與本地 Maven 快取掛載。 |
| **05** | [05-SonarQube-Token與GitLab變數配置.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/05-SonarQube-Token與GitLab變數配置.md) | SonarQube 全域掃描 Token 產生、GitLab Group/Project CI/CD 變數矩陣（**取消 Protect** 關鍵原則）。 |
| **06** | [06-GitLab-CI-Pipeline配置與踩坑彙總.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/06-GitLab-CI-Pipeline配置與踩坑彙總.md) | 流水線階段階梯設計、分支觸發條件，以及包含網路解析失敗等**六大排查踩坑對照表**。 |
| **08** | [08-建立dev分支並設為預設分支操作指南.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/08-建立dev分支並設為預設分支操作指南.md) | 本機建立 `dev` 分支、推送到 GitLab 遠端倉庫並在 Web 介面設定為 Default Branch 的標準操作。 |
| **09** | [09-GitLab-CI執行全流程與預期結果驗證手冊.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/09-GitLab-CI執行全流程與預期結果驗證手冊.md) | 流水線各階段控制台日誌範例，以及在 GitLab、SonarQube 與 Nexus 三大系統的最終預期驗證標準。 |
| **10** | [10-GitLab-CI的Tag機制與版本發布策略指引.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/10-GitLab-CI的Tag機制與版本發布策略指引.md) | Git Tag 版本發布策略（快照 vs 正式發布）與 GitLab Runner 免寫標籤調度機制的深度解析。 |
| **14** | [14-代碼推送GitLab至Nexus製品庫查驗與排查指引手冊.md](file:///d:/桌面/MonoRepository/infra-project/doc/01-基礎設施架構/14-代碼推送GitLab至Nexus製品庫查驗與排查指引手冊.md) | 本地多模組代碼推送至 GitLab、自動觸發 CI/CD 發布至 Nexus 3 之全流程操作、Web 控制台 6 大製品查驗與排查指南。 |

---

## 二、分類目錄：【02-後續開發設計】

> **目錄路徑**：[doc/02-後續開發設計](file:///d:/桌面/MonoRepository/infra-project/doc/02-後續開發設計)  
> **核心定位**：專注於 Java 底層程式碼規範、POM 打包原則、依賴解耦（Port-Adapter）、版本治理（BOM）與自定義 Starters 的後續開發規格。

| 編號 | 文件名稱 | 核心主題說明 |
| :---: | :--- | :--- |
| **07** | [07-POM與GitLab-CI整合配置規範手冊.md](file:///d:/桌面/MonoRepository/infra-project/doc/02-後續開發設計/07-POM與GitLab-CI整合配置規範手冊.md) | `pom.xml` 核心參數（Library JAR vs Fat JAR 規範）、`settings.xml` 環境變數動態脫敏注入技術手冊。 |
| **11** | [11-底層模組多模組拆分與Port-Adapter架構設計手冊.md](file:///d:/桌面/MonoRepository/infra-project/doc/02-後續開發設計/11-底層模組多模組拆分與Port-Adapter架構設計手冊.md) | **【後續開發核心規格書】** 徹底解決依賴膨脹，涵蓋 `core-bom` 版本治理、`core-common` 純 Java 契約、`core-starter-jpa`、`core-starter-kafka` Starters 與六角架構完整實踐與路線圖。 |
| **12** | [12-雙EDA架構設計規格_Kafka與RabbitMQ語義化Port-Adapter實踐手冊.md](file:///d:/桌面/MonoRepository/infra-project/doc/02-後續開發設計/12-雙EDA架構設計規格_Kafka與RabbitMQ語義化Port-Adapter實踐手冊.md) | **【雙 EDA 核心架構手冊】** 採用方案 A（DDD 語義化 Port 拆分），解耦 Kafka 領域事件串流與 RabbitMQ 延遲任務隊列之完整設計規範。 |
| **13** | [13-各子模組工程規範與依賴清單詳解.md](file:///d:/桌面/MonoRepository/infra-project/doc/02-後續開發設計/13-各子模組工程規範與依賴清單詳解.md) | **【個別模組工程詳解】** 5 大獨立子模組（BOM、Common、JPA、Kafka、RabbitMQ）之 POM 定義、套件結構與導出 Bean 清單。 |
| **15** | [15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md](file:///d:/桌面/MonoRepository/infra-project/doc/02-後續開發設計/15-下游微服務引入Nexus私庫依賴與配置實踐手冊.md) | **【下游引進實戰手冊】** 下游業務微服務自 Nexus `maven-public` 引入 `core-bom` 與各 Starters 之 `settings.xml` 配置、SNAPSHOT 開啟技巧與完整實踐。 |
