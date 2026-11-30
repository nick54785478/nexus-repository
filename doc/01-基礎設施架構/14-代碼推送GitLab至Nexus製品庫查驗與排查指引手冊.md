# 代碼推送 GitLab 至 Nexus 製品庫查驗與排查指引手冊

本手冊提供從本機代碼提交推送至 GitLab、觸發自動化 CI/CD 流水線，到最終在 **Nexus 3 私有製品庫** 查驗多模組二進位製品（JAR / POM）的**完整操作流程、頁面定位指引、製品目錄清單與故障排查清單**。

---

## 一、核心結論與架構全景

### 1. 推送後 Nexus 上看得到嗎？
**是的，只要 CI/CD 流水線順利通過，Nexus 上保證看得到。**  
底層多模組架構（`core-module`）已配置完整的 GitLab CI/CD 流水線（[.gitlab-ci.yml](file:///d:/桌面/MonoRepository/infra-project/core-module/.gitlab-ci.yml)）。當您將代碼推送到 `dev` 分支時，會自動依序觸發編譯測試、代碼品質掃描與二進位製品自動部署。

### 2. CI/CD 流水線執行全鏈路

```mermaid
flowchart TD
    subgraph Local ["1. 本機開發環境"]
        DevCode["本地多模組代碼 (core-module)"]
        GitPush["git push origin dev"]
        DevCode --> GitPush
    end

    subgraph GitLabCI ["2. GitLab CI/CD 自動化流水線"]
        Stage1["階段 1: build-and-test\n(mvn clean test - 13項單元測試)"]
        Stage2["階段 2: sonarqube-check\n(SonarQube 品質門禁掃描)"]
        Stage3["階段 3: deploy-snapshot\n(mvn deploy 容器內部私庫投遞)"]
        
        GitPush --> Stage1
        Stage1 --> Stage2
        Stage2 --> Stage3
    end

    subgraph Nexus3 ["3. Nexus 3 私有製品庫 (Port 8081)"]
        SnapRepo["儲存庫: maven-snapshots\n(快照版倉庫)"]
        PublicGroup["虛擬組: maven-public\n(對外統一聚合入口)"]
        
        Stage3 -->|HTTP POST 授權發布| SnapRepo
        SnapRepo -.->|聚合快照| PublicGroup
    end

    subgraph Verify ["4. 人工驗證與下游消費"]
        WebUI["Nexus 網頁控制台查驗\n(http://localhost:8081)"]
        Downstream["下游業務微服務\n(引入 core-bom 下載依賴)"]
        
        SnapRepo --> WebUI
        PublicGroup --> Downstream
    end
```

---

## 二、推送前關鍵前置檢核（Pre-flight Checklist）

在執行 `git push origin dev` 之前，請務必確認以下環境與變數設定已就緒，避免 Pipeline 執行失敗：

### 1. 容器健康狀態檢查
確認以下 5 大核心容器皆處於 `Up` 或 `healthy` 狀態：
- `infra-gitlab`（Port 8888）：Git 倉庫託管中心
- `infra-gitlab-runner`：CI 任務調度執行器
- `infra-sonarqube`（Port 9000）：靜態代碼分析
- `infra-sonarqube-db`：SonarQube 資料庫
- `infra-nexus`（Port 8081）：Maven 製品庫

### 2. GitLab CI/CD Variables 變數檢核（極重要）
進入 GitLab 專案：`http://localhost:8888/infra-group/core-module` ➔ **Settings** ➔ **CI/CD** ➔ **Variables**：

| 變數名稱 (Key) | 說明 / 預設值 | 注意事項 |
| :--- | :--- | :--- |
| `NEXUS_USER` | Nexus 部署帳號（如 `admin` 或 `ci-deployer`） | **必須取消勾選「Protect variable」**（因為 `dev` 分支非 Protected 分支） |
| `NEXUS_PASSWORD` | Nexus 對應帳號之密碼 | **必須取消勾選「Protect variable」**，並勾選「Mask variable」 |
| `SONAR_TOKEN` | SonarQube 全域或專案掃描 Token | **必須取消勾選「Protect variable」**，若未填或過期將卡在 `quality` 階段 |

---

## 三、代碼提交與推送標準操作

若一切檢核無誤，於本機執行代碼提交與推送：

```bash
# 1. 進入多模組專案目錄
cd "d:\桌面\MonoRepository\infra-project\core-module"

# 2. 確認目前分支為 dev
git checkout dev

# 3. 查看變更檔案狀態
git status

# 4. 加入所有新增與修改檔案（包含 5 大子模組與文件）
git add .

# 5. 提交 commit
git commit -m "feat: complete multi-module refactor with pure common, JPA, Kafka, RabbitMQ starters"

# 6. 推送至 GitLab 遠端 dev 分支
git push origin dev
```

---

## 四、Nexus 3 查驗指引（具體在哪裡看？）

當 GitLab CI 頁面的三個 Stages 全部亮起綠色勾勾（`Passed`）後，即可前往 Nexus 查驗發布結果。

### 1. 登入 Nexus 3 網頁控制台
- **網址**：[http://localhost:8081](http://localhost:8081)
- **登入**：點選右上角 **Sign in**（輸入管理員或工程師帳號密碼）。

---

### 2. 方式一：目錄樹狀檢視（Browse - 最直觀）
1. 點擊頂部導覽列的 **「Browse」（立方體/魔術方塊圖示）**。
2. 在左側清單中點擊 **「Browse」** 子選單。
3. 在倉庫清單中，點選 **`maven-snapshots`**（快照版倉庫）。
4. 依序展開樹狀目錄：
   ```text
   com/
   └── infra/
   ```
5. 此處您將看到本次多模組拆分發布的 **6 個核心製品目錄**：

```text
com/infra/
├── core-module/                  <-- 聚合父工程 POM
│   └── 1.0.0-SNAPSHOT/
│       ├── core-module-1.0.0-20261128.xxxxxx-1.pom
│       └── maven-metadata.xml
│
├── core-bom/                     <-- 依賴版本治理 BOM POM
│   └── 1.0.0-SNAPSHOT/
│       ├── core-bom-1.0.0-20261128.xxxxxx-1.pom
│       └── maven-metadata.xml
│
├── core-common/                  <-- 純 Java 領域事件/模型/Port 介面
│   └── 1.0.0-SNAPSHOT/
│       ├── core-common-1.0.0-20261128.xxxxxx-1.jar
│       ├── core-common-1.0.0-20261128.xxxxxx-1-sources.jar
│       ├── core-common-1.0.0-20261128.xxxxxx-1-javadoc.jar
│       └── maven-metadata.xml
│
├── core-starter-jpa/             <-- JPA 審計自動裝配切片
│   └── 1.0.0-SNAPSHOT/
│       ├── core-starter-jpa-1.0.0-20261128.xxxxxx-1.jar
│       ├── core-starter-jpa-1.0.0-20261128.xxxxxx-1-sources.jar
│       └── maven-metadata.xml
│
├── core-starter-kafka/           <-- Kafka 雙 Publisher 基礎設施切片
│   └── 1.0.0-SNAPSHOT/
│       ├── core-starter-kafka-1.0.0-20261128.xxxxxx-1.jar
│       ├── core-starter-kafka-1.0.0-20261128.xxxxxx-1-sources.jar
│       └── maven-metadata.xml
│
└── core-starter-rabbitmq/        <-- RabbitMQ 延遲佇列基礎設施切片
    └── 1.0.0-SNAPSHOT/
        ├── core-starter-rabbitmq-1.0.0-20261128.xxxxxx-1.jar
        ├── core-starter-rabbitmq-1.0.0-20261128.xxxxxx-1-sources.jar
        └── maven-metadata.xml
```

---

### 3. 方式二：全域檢索（Search - 最快捷）
1. 點擊頂部或左側導覽列的 **「Search」**。
2. 選擇搜尋格式 **「Maven」**。
3. 填入搜尋欄位：
   - **Group**：`com.infra`
   - **Version**：`1.0.0-SNAPSHOT`
4. 點擊 **Search** 按鈕，右側清單會直接條列出所有 6 個組件，點擊任一組件可檢視其 SHA-1、MD5 校驗碼及依賴 XML 引用片段。

---

## 五、下游微服務如何拉取與驗證

發布至 Nexus 後，其他業務微服務（如 `order-service`、`user-service`）便可透過私庫直接依賴使用。

### 1. 下游微服務的 `pom.xml` 配置規範

```xml
<!-- 1. 於 dependencyManagement 引入 core-bom 鎖定版本 -->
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

<!-- 2. 在 dependencies 中依需求按需引入（無需寫版本號） -->
<dependencies>
    <!-- 純領域模型與 Port 介面 -->
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-common</artifactId>
    </dependency>

    <!-- 若需要 Kafka 訊息發布能力 -->
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-kafka</artifactId>
    </dependency>

    <!-- 若需要 JPA 自動審計 -->
    <dependency>
        <groupId>com.infra</groupId>
        <artifactId>core-starter-jpa</artifactId>
    </dependency>
</dependencies>
```

### 2. 開發人員本地 `~/.m2/settings.xml` 配置
為了讓開發者本機能從 Nexus 下載 `1.0.0-SNAPSHOT`，需於 Maven `settings.xml` 中指向 Nexus 的 `maven-public` 鏡像組：

```xml
<mirrors>
    <mirror>
        <id>infra-nexus</id>
        <mirrorOf>*</mirrorOf>
        <name>Infra Nexus Public Group</name>
        <url>http://localhost:8081/repository/maven-public/</url>
    </mirror>
</mirrors>
```

---

## 六、常見異常與故障排查清單（Troubleshooting）

| 異常現象 | 常見根本原因 | 解決方法 |
| :--- | :--- | :--- |
| **Pipeline 卡在 `sonarqube-check` 失敗** | 1. `SONAR_TOKEN` 未設定或過期。<br>2. GitLab 變數設為「Protected」，非保護分支讀不到。 | 1. 登入 SonarQube 重發 Token。<br>2. 前往 GitLab 變數設定，**取消勾選 Protect variable**。 |
| **`deploy-snapshot` 報錯 401 Unauthorized** | 1. `NEXUS_USER` 或 `NEXUS_PASSWORD` 錯誤。<br>2. 變數設為「Protected」，Runner 讀取為空字串。 | 1. 檢查密碼是否正確。<br>2. 確保 GitLab 變數中取消 Protected 限制。 |
| **`deploy-snapshot` 報錯 400 Repository is not snapshot** | `pom.xml` 的版本號未包含 `-SNAPSHOT`，卻投遞到 snapshot 倉庫。 | 確保目前開發版號結尾具備 `-SNAPSHOT`（例如 `1.0.0-SNAPSHOT`）。 |
| **Nexus 只看到 parent，沒看到子模組** | 根目錄 `pom.xml` 未正確宣告 `<modules>` 聚合子模組。 | 確認根目錄 `pom.xml` 具備 `<modules>` 宣告，且本地 `mvn clean test` 顯示 6 個模組 Reactor Build。 |
| **正式版想發到 `maven-releases` 倉庫** | 目前推送的是分支（`dev`），不是 Tag。 | 需將版號改為正式版（例如 `1.0.0`），合併至 `main` 分支並建立 Git Tag（如 `v1.0.0`），將自動觸發 `deploy-release`。 |

---

## 七、進階觀測：Nexus 儲存庫健康度檢查（Health Check）與資安紅標詳解

在登入 Nexus 3 網頁控制台瀏覽儲存庫列表時，在 `maven-central` 一欄的 **Health Check** 欄位中，常會看到如下圖所示的彩色警示膠囊標籤：

![Nexus Health Check 狀態](./images/nexus-health-check.png)

### 1. 什麼是 Repository Health Check (RHC)？
這是 Sonatype Nexus 內建的**開源安全漏洞與合規性分析服務**（基於 Sonatype OSS Index 資料庫）。當 Nexus 聯網時，它會自動針對儲存庫中快取的第三方開源元件進行比對，標註出全球公開已知的 CVE 安全漏洞（Common Vulnerabilities and Exposures）。

### 2. 欄位中各顏色與數字的意義解碼

| 標籤樣式 | 範例數字 | 風險等級 (Severity Level) | 詳細說明 |
| :---: | :---: | :--- | :--- |
| 🔴 **紅色膠囊** | **190** | **嚴重 / 高風險漏洞 (Critical & High)** | 對應 CVSS 漏洞評分 **7.0 ~ 10.0** 的已知高危漏洞（如早期版本出現過的遠端代碼執行 RCE、反序列化繞過漏洞等）。 |
| 🟠 **橘色膠囊** | **39** | **中度風險漏洞 (Medium)** | 對應 CVSS 漏洞評分 **4.0 ~ 6.9** 的中危漏洞（如阻斷服務 DoS、資訊洩漏、越權存取等）。 |
| 🟢 **綠色盾牌** | **0** | **低風險漏洞 (Low)** | 對應 CVSS 評分 **0.1 ~ 3.9** 的輕微威脅或授權合規風險。此處顯示為 0 代表無低風險問題。 |

### 3. 常見疑問：這代表我們開發的代碼有資安漏洞嗎？

> **答案：不是，這與我們自行編寫的 `core-module` 業務與基礎設施代碼完全無關。**

- **對象是「第三方開源相依性」**：
  該指標僅出現在 **`maven-central`** 這一列。因為它是 **Proxy（代理儲存庫）**，當本地或 CI 流水線在編譯 Maven 專案時，下載了數以百計的外部官方 Jar 包（例如 Spring Boot 依賴、Kafka Client、Jackson、Netty、日誌框架等歷史過渡版本），Nexus 自動對這些已快取的第三方二進位包進行掃描。
- **我們自己的製品安全性**：
  我們自己打包上傳的內部切片模組是存放在 **`maven-snapshots`**（快照庫），專門隔離儲存內部代碼，不屬於外部代理庫的範疇。

### 4. 對日常開發是否有影響？處置指引為何？

1. **不影響構建與下載**：
   Health Check 僅作為**透明化的資安觀測儀表板**，不會中斷依賴拉取，亦不會阻礙 CI/CD 流水線或應用程式的啟動。
2. **如何查看具體漏洞細節**：
   直接點擊該紅色或橘色膠囊，Nexus 會彈出詳細清單視窗，展示：
   - 具體是哪個第三方套件（如 `com.fasterxml.jackson.core:jackson-databind:2.x` 或某個舊版輔助庫）。
   - 對應的 **CVE 編號** 與威脅描述。
   - 官方建議修復或升級的目標安全版本。
3. **企業級 DevSecOps 改善建議**：
   未來若企業內部有嚴格的資安合規（弱點掃描）稽核需求，只需在多模組根目錄的 [core-module/pom.xml](file:///d:/桌面/MonoRepository/infra-project/core-module/pom.xml) 或 [core-bom/pom.xml](file:///d:/桌面/MonoRepository/infra-project/core-module/core-bom/pom.xml) 中，透過 `<dependencyManagement>` 明確指定覆蓋升級該問題 Jar 包的最新穩定版號即可消除警示。

