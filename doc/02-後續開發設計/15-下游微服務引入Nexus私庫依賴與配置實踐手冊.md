# 15 - 下游微服務引入 Nexus 私庫依賴與配置實踐手冊

本手冊為後端開發者與 DevOps 人員提供**下游業務微服務（如 `demo-service`、`order-service`、`payment-service` 等）如何自內部 Nexus 3 私有製品庫引入 `blcpgt-infra-sdk` 獨立切片**的完整配置指南、IDEA 驗證作法與常見避坑清單。

---

## 一、核心結論與依賴引進原則

1. **無需手動 Publish（零人工介入）**：
   - GitLab CI/CD 的 `deploy-snapshot` 階段在代碼合併至 `dev` 分支時，已自動將全系列 SDK 製品上傳至 Nexus。
   - 製品一經上傳，即處於隨時可被下游消費的就緒狀態。
2. **統一入口原則（Virtual Repository Group）**：
   - 下游專案無需分別配置 Snapshot 或 Release 倉庫，**一律統一指向 Nexus 的虛擬聚合群組 `maven-public`**。
3. **BOM 統一版本治理（Single Source of Truth）**：
   - 下游專案透過 **`blcpgt-infra-bom`** 鎖定版本，各微服務引入子模組時嚴禁硬編碼 `<version>`。
4. **真正個別按需引入（Standalone Slicing）**：
   - 每個 Starter 皆內聚專屬對外介面；例如只需要雪花發號就只引 `blcpgt-infra-starter-id`，只需要 RabbitMQ 延遲就只引 `blcpgt-infra-starter-rabbitmq`（皆無須強制引入 `blcpgt-infra-core`）。

---

## 二、Nexus 倉庫群組架構全景

```mermaid
flowchart TD
    subgraph Downstream ["下游業務微服務開發端"]
        DevM2["專案專屬 settings.xml 或 ~/.m2/settings.xml"]
        ServicePOM["業務服務 pom.xml 引入 blcpgt-infra-bom"]
        DevM2 -.-> ServicePOM
    end

    subgraph NexusGroup ["Nexus 3 虛擬聚合端點 Port 8081"]
        MavenPublic["maven-public 統一入口<br/>http://localhost:8081/repository/maven-public/"]
    end

    subgraph InternalRepos ["內部私有倉庫 Hosted"]
        SnapRepo["maven-snapshots<br/>(開發期: 1.0.0-SNAPSHOT)"]
        RelRepo["maven-releases<br/>(正式版: 1.0.0)"]
    end

    subgraph ProxyRepos ["外部代理倉庫 Proxy"]
        CentralProxy["maven-central<br/>(快取 Maven 官方外部套件)"]
    end

    ServicePOM -->|Maven 統一拉取請求| MavenPublic
    MavenPublic -->|聚合導向| SnapRepo
    MavenPublic -->|聚合導向| RelRepo
    MavenPublic -->|代理快取| CentralProxy
```

---

## 三、Maven `settings.xml` 配置方案（二擇一）

### 方案 A：專案專屬 `settings.xml` ＋ IntelliJ IDEA Override（最推薦，免汙染本機全域環境）

1. 在下游微服務根目錄放置專案專屬的 `settings.xml`（範例見 [demo-service/settings.xml](../../demo-service/settings.xml)）：
```xml
<?xml version="1.0" encoding="UTF-8"?>
<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
          xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.0.0 http://maven.apache.org/xsd/settings-1.0.0.xsd">

    <!-- 1. 私庫認證配置（注意：Maven settings.xml 不支援 Bash 的 ${env.VAR:-default} 預設值語法！） -->
    <servers>
        <server>
            <id>infra-nexus-public</id>
            <username>ci-deployer</username>
            <password>password123</password>
        </server>
    </servers>

    <!-- 2. 全域鏡像攔截：將依賴下載請求導向 Nexus maven-public -->
    <mirrors>
        <mirror>
            <id>infra-nexus-public</id>
            <mirrorOf>*</mirrorOf>
            <name>Infra Nexus Public Group</name>
            <url>http://localhost:8081/repository/maven-public/</url>
        </mirror>
    </mirrors>

    <!-- 3. 開啟 Snapshots 快照版下載支援 -->
    <profiles>
        <profile>
            <id>nexus-profile</id>
            <activation>
                <activeByDefault>true</activeByDefault>
            </activation>
            <repositories>
                <repository>
                    <id>infra-nexus-public</id>
                    <url>http://localhost:8081/repository/maven-public/</url>
                    <releases>
                        <enabled>true</enabled>
                    </releases>
                    <snapshots>
                        <enabled>true</enabled>
                        <updatePolicy>always</updatePolicy>
                    </snapshots>
                </repository>
            </repositories>
        </profile>
    </profiles>
</settings>
```

2. 在 IntelliJ IDEA 中指定該檔案：
   - 開啟 **Settings** (`Ctrl + Alt + S`) $\rightarrow$ **Build, Execution, Deployment** $\rightarrow$ **Build Tools** $\rightarrow$ **Maven**。
   - 勾選 **User settings file** 後方的 **Override**，指向該專案的 `settings.xml`。
   - 點選右側 Maven 面板左上角 🔄 **Reload All Maven Projects**，並雙擊 Lifecycle 的 `clean` 與 `compile` 驗證輸出 `BUILD SUCCESS`。

### 方案 B：本機全域 `~/.m2/settings.xml` 配置（所有專案共用）
將上述 `settings.xml` 複製至本機使用者目錄即可：
- **Windows**：`C:\Users\<你的使用者名稱>\.m2\settings.xml`
- **Linux / macOS**：`~/.m2/settings.xml`

---

## 四、下游微服務 `pom.xml` 宣告範例

### 範例 1：極簡按需引入（只需雪花 ID，零多餘依賴）
```xml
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

<dependencies>
    <!-- 獨立切片：完全不需引入 blcpgt-infra-core、JPA、Kafka 或 RabbitMQ -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-id</artifactId>
    </dependency>
</dependencies>
```

### 範例 2：完整業務微服務（如 `order-service`：共用基座 + JPA + Kafka + ID）
```xml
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

<dependencies>
    <!-- 1. 跨專案共用純 Java 核心（ApiResponse, BaseEvent 介面, BaseException） -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-core</artifactId>
    </dependency>

    <!-- 2. JPA 自動審計、BaseEntity、BaseRepository 與使用者上下文介面 -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-jpa</artifactId>
    </dependency>

    <!-- 3. Kafka 事件與常規訊息發布器 -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-kafka</artifactId>
    </dependency>

    <!-- 4. 雪花主鍵與 DB 連續流水號 -->
    <dependency>
        <groupId>com.blcpgt.sdk</groupId>
        <artifactId>blcpgt-infra-starter-id</artifactId>
    </dependency>
</dependencies>
```

---

## 五、實戰檢驗與命令列驗證

```bash
# 1. 指定專案 settings.xml 解析並下載依賴
mvn dependency:resolve -s settings.xml

# 2. 強制向 Nexus 拉取最新 SNAPSHOT 快照（-U 忽略當日本地快取）
mvn clean compile -s settings.xml -U

# 3. 查驗 SDK 依賴樹結構，確認無多餘模組被拉入
mvn dependency:tree -s settings.xml -Dincludes=com.blcpgt.sdk:*
```

---

## 六、常見異常與實戰避坑速查表（FAQ）

| # | 異常現象 | 根本原因 (Root Cause) | 具體解決方案 |
| :--- | :--- | :--- | :--- |
| **1** | **認證失敗 `401 Unauthorized`**（即使設定了帳密） | 在 `settings.xml` 誤用了 Bash 預設值語法 `${env.NEXUS_USER:-ci-deployer}`。**Maven XML 解析器不支援 `:-` 預設值語法**，會把整個字串當成帳號原樣送出。 | 本地開發 `settings.xml` 直接寫明帳號密碼，或在 CI 環境嚴格使用純 `${env.NEXUS_USER}` / `${env.NEXUS_PASSWORD}` 並於 GitLab CI Variables 注入。 |
| **2** | **找不到快照依賴**<br>`Could not find artifact com.blcpgt.sdk:blcpgt-infra-bom:pom:1.0.0-SNAPSHOT` | Maven 預設關閉快照版下載，未啟用 `<snapshots><enabled>true</enabled></snapshots>`。 | 在 `settings.xml` 的 `<profile>`（記得加 `<activeByDefault>true</activeByDefault>`）明確開啟 snapshots。 |
| **3** | **拉取不到最新底層代碼** | 本地 `.m2` 快取了當日的舊 Snapshot 快照檔案。 | 執行 `mvn clean compile -U`，或在 IDEA Maven 面板重新 Reload 強制拉取最新時間戳版本。 |
| **4** | **連線逾時或拒絕連線**<br>`Connection refused: localhost:8081` | Docker 容器 `infra-nexus` 未啟動或尚未完成初始化。 | 執行 `docker ps` 確認 `infra-nexus` 處於 running / healthy 狀態，並以瀏覽器開啟 `http://localhost:8081` 確認。 |
| **5** | **正式版與快照版切換時機** | 開發階段使用 `1.0.0-SNAPSHOT`；在 GitLab 建立正式 Tag（如 `v1.0.0`）發布至 `maven-releases` 後，即可切換正式版號。 | 上線前將下游 `blcpgt-infra-bom` 版本由 `1.0.0-SNAPSHOT` 改為正式版 `1.0.0`，確保建置 100% 可重現。 |
