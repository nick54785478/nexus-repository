# GitLab CI 執行全流程與預期結果驗證手冊

本手冊詳細記錄底層共用庫（`core-module`）在觸發 GitLab CI/CD 後的**完整操作流程**、各階段**控制台預期日誌**，以及 **GitLab**、**SonarQube** 與 **Nexus 3** 三大系統的**最終預期結果驗證標準**。

---

## 一、流水線架構與觸發機制

```mermaid
flowchart TD
    subgraph GitEvents ["Git 觸發事件"]
        PushDev["推送至 dev / develop 分支"]
        PushTag["推送 Release Tag (如 v1.0.0)"]
    end

    subgraph PipelineStages ["GitLab CI 流水線階段"]
        Stage1["階段 1: build-and-test\n(單元測試 + 測試報告 + JaCoCo 涵蓋率)"]
        Stage2["階段 2: sonarqube-check\n(靜態程式碼品質掃描 + Quality Gate 門禁)"]
        Stage3A["階段 3A: deploy-snapshot\n(自動發布快照包至 Nexus)"]
        Stage3B["階段 3B: deploy-release\n(自動發布正式包至 Nexus)"]
    end

    subgraph Targets ["目標系統落地結果"]
        GitLabUI["GitLab 頁面: Pipeline Passed (綠勾) + Artifacts"]
        SonarUI["SonarQube (Port 9000): Quality Gate Passed"]
        NexusSnap["Nexus (maven-snapshots): core-module-1.0.0-SNAPSHOT.jar"]
        NexusRel["Nexus (maven-releases): core-module-1.0.0.jar"]
    end

    PushDev --> Stage1
    PushTag --> Stage1
    Stage1 --> Stage2
    Stage2 -->|dev 分支| Stage3A
    Stage2 -->|Release Tag| Stage3B

    Stage1 -.-> GitLabUI
    Stage2 -.-> SonarUI
    Stage3A -.-> NexusSnap
    Stage3B -.-> NexusRel
```

---

## 二、完整操作流程

### 情境 A：日常開發迭代（發布 SNAPSHOT 快照版）

1. **本地修改代碼並提交**：
   ```bash
   cd d:\桌面\MonoRepository\infra-project\core-module
   git checkout dev
   # 進行業務修改...
   git add .
   git commit -m "feat: update infrastructure component"
   ```
2. **推送至遠端 `dev` 分支**：
   ```bash
   git push origin dev
   ```
3. **自動觸發**：GitLab 接收到推送後，自動排程執行 `build-and-test` $\rightarrow$ `sonarqube-check` $\rightarrow$ `deploy-snapshot`。

---

### 情境 B：正式版本發布（發布 Release 正式版）

1. **修改 `pom.xml` 版號**：
   將 `<version>1.0.0-SNAPSHOT</version>` 改為正式版號 `<version>1.0.0</version>`。
2. **提交並合併至 `main` 分支，打上版本標籤**：
   ```bash
   git add pom.xml
   git commit -m "chore: release version 1.0.0"
   git tag v1.0.0
   git push origin v1.0.0
   ```
3. **自動觸發**：流水線會觸發 `deploy-release`，校驗非 SNAPSHOT 後自動發布至 `maven-releases` 倉庫。

---

## 三、各階段執行細節與控制台預期日誌

### 1. 階段 1：`build-and-test` (編譯與單元測試)
- **執行指令**：`mvn $MAVEN_CLI_OPTS clean test`
- **控制台預期輸出**：
  ```text
  [INFO] -------------------------------------------------------
  [INFO]  T E S T S
  [INFO] -------------------------------------------------------
  [INFO] Running com.infra.InfraApplicationTests
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: ... s
  [INFO] Results:
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
  [INFO] ------------------------------------------------------------------------
  [INFO] BUILD SUCCESS
  [INFO] ------------------------------------------------------------------------
  Uploading artifacts...
  target/surefire-reports/: found 2 matching files
  target/jacoco.exec: found 1 matching files
  Uploading artifacts as "archive" to coordinator... ok
  Job succeeded
  ```

---

### 2. 階段 2：`sonarqube-check` (代碼品質與門禁分析)
- **執行指令**：`mvn $MAVEN_CLI_OPTS org.sonarsource.scanner.maven:sonar-maven-plugin:sonar ...`
- **控制台預期輸出**：
  ```text
  [INFO] SonarQube version: 9.9.x / 10.x
  [INFO] Sensor JaCoCo XML Report Importer [jacoco]
  [INFO] Sensor JaCoCo XML Report Importer [jacoco] (done) | time=...ms
  [INFO] ANALYSIS SUCCESSFUL, you can find the results at: http://infra-sonarqube:9000/dashboard?id=core-module
  [INFO] Note that you will be able to access the updated dashboard once the server has processed the submitted analysis report
  [INFO] More about the report processing at http://infra-sonarqube:9000/api/ce/task?id=...
  [INFO] QUALITY GATE STATUS: PASSED
  [INFO] BUILD SUCCESS
  Job succeeded
  ```

---

### 3. 階段 3：`deploy-snapshot` (Nexus 快照自動發布)
- **執行指令**：`mvn $MAVEN_CLI_OPTS deploy -DskipTests -Dspring-boot.repackage.skip=true`
- **控制台預期輸出**：
  ```text
  [INFO] --- maven-source-plugin: attach-sources ---
  [INFO] Building jar: .../core-module-1.0.0-SNAPSHOT-sources.jar
  [INFO] --- maven-javadoc-plugin: attach-javadocs ---
  [INFO] Building jar: .../core-module-1.0.0-SNAPSHOT-javadoc.jar
  [INFO] --- maven-deploy-plugin: deploy ---
  [INFO] Uploading to nexus-snapshots: http://infra-nexus:8081/repository/maven-snapshots/com/infra/core-module/1.0.0-SNAPSHOT/core-module-1.0.0-xxxxxx-1.jar
  [INFO] Uploaded to nexus-snapshots: http://infra-nexus:8081/repository/maven-snapshots/... (xxx KB)
  [INFO] Uploading to nexus-snapshots: http://infra-nexus:8081/repository/maven-snapshots/.../core-module-1.0.0-xxxxxx-1-sources.jar
  [INFO] Uploading to nexus-snapshots: http://infra-nexus:8081/repository/maven-snapshots/.../core-module-1.0.0-xxxxxx-1-javadoc.jar
  [INFO] Uploading to nexus-snapshots: http://infra-nexus:8081/repository/maven-snapshots/.../core-module-1.0.0-xxxxxx-1.pom
  [INFO] ------------------------------------------------------------------------
  [INFO] BUILD SUCCESS
  [INFO] ------------------------------------------------------------------------
  Job succeeded
  ```

---

## 四、三大系統預期結果驗證標準

流水線全部執行完畢後，請依序至以下三大平台驗證產出物：

### 驗證 1：GitLab 網頁端 ([http://localhost:8888](http://localhost:8888))

1. **Pipeline 狀態**：
   - 進入 `infra-group/core-module` $\rightarrow$ **Build $\rightarrow$ Pipelines**。
   - Pipeline 狀態顯示為綠色 **`Passed`**。
   - 三個階段圖示皆為綠色打勾：
     - `build-and-test` (Passed)
     - `sonarqube-check` (Passed)
     - `deploy-snapshot` (Passed)
2. **產出物 (Job Artifacts)**：
   - 點進 `build-and-test` Job，右側側邊欄的 **Job Artifacts** 提供下載按鈕：
     - 包含單元測試報告 `target/surefire-reports/`
     - 包含測試覆蓋率資料 `target/jacoco.exec`

---

### 驗證 2：SonarQube 儀表板 ([http://localhost:9000](http://localhost:9000))

1. **自動建立專案**：
   - 首頁專案清單中自動出現名為 **`core-module`** 的專案。
2. **Quality Gate 指標**：
   - 專案首頁右上角顯眼標記為綠色 **`Passed`**。
3. **品質評級指標**：
   - **Reliability (可靠性)**：`A` (0 Bugs)
   - **Security (安全性)**：`A` (0 Vulnerabilities, 0 Security Hotspots)
   - **Maintainability (可維護性)**：`A` (0 Code Smells)
   - **Coverage (涵蓋率)**：顯示由 JaCoCo 上傳解析出的單元測試涵蓋百分比。

---

### 驗證 3：Nexus 3 私庫儲存庫 ([http://localhost:8081](http://localhost:8081))

1. **瀏覽倉庫目錄**：
   - 點擊頂部 **Browse** $\rightarrow$ 點擊 **`maven-snapshots`**（或聚合入口 `maven-public`）。
2. **目錄結構導覽**：
   - 展開目錄路徑：`com` $\rightarrow$ `infra` $\rightarrow$ `core-module` $\rightarrow$ `1.0.0-SNAPSHOT`。
3. **預期產出的 4 大關鍵製品 (Artifacts)**：
   - 📦 `core-module-1.0.0-<時間戳記>-<序號>.jar`：**標準 Library JAR 檔**（供下游微服務引用）。
   - 📦 `core-module-1.0.0-<時間戳記>-<序號>-sources.jar`：**原始碼包**（微服務在 IDE 可按 F3 瀏覽源碼）。
   - 📦 `core-module-1.0.0-<時間戳記>-<序號>-javadoc.jar`：**API 說明文件包**。
   - 📄 `core-module-1.0.0-<時間戳記>-<序號>.pom`：**Maven 座標與相依設定描述檔**。

---

## 五、下游業務微服務驗證與使用方式

底層庫發布成功後，其他業務微服務（如 `auth-service`、`iam-platform`）即可直接在 `pom.xml` 中引入使用：

### 1. 引入依賴
```xml
<dependency>
    <groupId>com.infra</groupId>
    <artifactId>core-module</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

### 2. 執行依賴拉取驗證
在微服務專案目錄下執行：
```bash
mvn clean compile
```
- **預期結果**：Maven 會自動連線至 `http://localhost:8081/repository/maven-public/`，將剛才 CI 自動發布的 `core-module-1.0.0-SNAPSHOT.jar` 下載至本機的 `~/.m2/repository`，編譯順利通過，並能在 IDE 內直接點擊引用 `com.infra` 提供的類別與方法！
