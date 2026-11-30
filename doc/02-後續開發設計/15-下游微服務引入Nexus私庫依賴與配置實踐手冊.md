# 下游微服務引入 Nexus 私庫依賴與配置實踐手冊

本手冊為架構師、後端開發工程師以及 DevOps 人員提供**下游業務微服務（如 `order-service`、`payment-service` 等）如何自內部 Nexus 3 私有製品庫引入 `core-module` 基礎設施切片**的完整配置手冊與最佳實踐。

---

## 一、核心結論與依賴引進原則

1. **無需手動 Publish（零人工介入）**：
   - GitLab CI/CD 的 `deploy-snapshot` 階段在代碼合併至 `dev` 分支時，已自動將 6 大製品上傳至 Nexus。
   - 製品一經上傳，即**處於隨時可被下游消費的發布就緒狀態**，無須在 Nexus 介面進行任何確認或手動發布。
2. **統一入口原則（Virtual Repository Group）**：
   - 下游專案無需分別配置 Snapshot 或 Release 倉庫，**一律統一指向 Nexus 的虛擬聚合群組 `maven-public`**。
3. **BOM 統一版本治理（Single Source of Truth）**：
   - 下游專案強制透過 `core-bom` 管理版本，各微服務引入 Starter 時嚴禁硬編碼 `<version>`，保證全公司微服務依賴版本一致性。
4. **切片隔離原則（On-Demand Slicing）**：
   - 業務模組依實際需求引入 `core-starter-jpa`、`core-starter-kafka` 或 `core-starter-rabbitmq`，避免非必要的胖 JAR（Fat Dependencies）污染。

---

## 二、Nexus 倉庫群組架構全景

Nexus 3 的 `maven-public` 儲存庫為一個**虛擬群組（Group Repository）**，它將內部私庫與外部代理庫自動聚合成單一存取端點：

```mermaid
flowchart TD
    subgraph Downstream ["下游業務微服務開發端"]
        DevM2["開發者本地環境 (~/.m2/settings.xml)"]
        ServicePOM["業務服務 pom.xml (引入 core-bom)"]
        DevM2 -.-> ServicePOM
    end

    subgraph NexusGroup ["Nexus 3 虛擬聚合端點 (Port 8081)"]
        MavenPublic["maven-public 統一入口\nhttp://localhost:8081/repository/maven-public/"]
    end

    subgraph InternalRepos ["內部私有倉庫 (Hosted)"]
        SnapRepo["maven-snapshots\n(目前存放: 1.0.0-SNAPSHOT)"]
        RelRepo["maven-releases\n(未來存放: 1.0.0 正式版)"]
    end

    subgraph ProxyRepos ["外部代理倉庫 (Proxy)"]
        CentralProxy["maven-central\n(快取 Maven 官方外部套件)"]
    end

    ServicePOM -->|Maven 統一拉取請求| MavenPublic
    MavenPublic -->|聚合導向| SnapRepo
    MavenPublic -->|聚合導向| RelRepo
    MavenPublic -->|代理快取| CentralProxy
```

---

## 三、方案 A：開發者全域配置指南（推薦標準作法）

透過配置本機 Maven 全域設定，讓本機所有專案自動具備解析 Nexus 私庫的能力。

### 1. 設定檔路徑
- **Windows**：`C:\Users\<你的使用者名稱>\.m2\settings.xml`
- **Linux / macOS**：`~/.m2/settings.xml`

### 2. 完整 `settings.xml` 配置範本

```xml
<?xml version="1.0" encoding="UTF-8"?>
<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
          xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.0.0 http://maven.apache.org/xsd/settings-1.0.0.xsd">

    <!-- 1. 認證配置 (若 Nexus 允許匿名讀取可省略；若關閉匿名需填寫讀取帳密) -->
    <servers>
        <server>
            <id>infra-nexus-public</id>
            <username>ci-deployer</username>
            <password>password123</password>
        </server>
    </servers>

    <!-- 2. 全域鏡像攔截：將所有依賴下載請求導向本地 Nexus maven-public -->
    <mirrors>
        <mirror>
            <id>infra-nexus-public</id>
            <mirrorOf>*</mirrorOf>
            <name>Infra Nexus Public Group</name>
            <url>http://localhost:8081/repository/maven-public/</url>
        </mirror>
    </mirrors>

    <!-- 3. 配置 Profile 開啟 Snapshots 快照版下載支援 -->
    <profiles>
        <profile>
            <id>nexus-profile</id>
            <repositories>
                <repository>
                    <id>infra-nexus-public</id>
                    <url>http://localhost:8081/repository/maven-public/</url>
                    <!-- 允許拉取正式 Release 版 -->
                    <releases>
                        <enabled>true</enabled>
                    </releases>
                    <!-- 關鍵：必須顯式啟用 snapshots，否則 Maven 預設拒絕拉取 1.0.0-SNAPSHOT -->
                    <snapshots>
                        <enabled>true</enabled>
                        <updatePolicy>always</updatePolicy>
                    </snapshots>
                </repository>
            </repositories>
        </profile>
    </profiles>

    <!-- 4. 預設啟動該 Profile -->
    <activeProfiles>
        <activeProfile>nexus-profile</activeProfile>
    </activeProfiles>

</settings>
```

> **重點提醒**：Maven 預設對中央倉庫關閉了快照版下載（`snapshots.enabled = false`）。因此在 `<profile>` 內部明確加入 `<snapshots><enabled>true</enabled></snapshots>` 是下游專案能順利拉取 `1.0.0-SNAPSHOT` 的核心關鍵。

---

## 四、方案 B：專案級 `pom.xml` 直連配置（免改本地環境）

若專案團隊不希望個別開發者手動修改 `~/.m2/settings.xml`，亦可直接在業務微服務的 `pom.xml` 中宣告倉庫來源：

```xml
<project>
    <!-- 在業務專案 pom.xml 直接宣告倉庫 -->
    <repositories>
        <repository>
            <id>infra-nexus-public</id>
            <name>Infra Nexus Public Repository</name>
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
</project>
```

---

## 五、下游微服務 `pom.xml` 宣告範例

### 1. 典型業務微服務（訂單服務範例）
假設 `order-service` 需要純 Java 領域契約、JPA 自動審計與 Kafka 領域事件發布，但不需要 RabbitMQ：

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.1.0</version>
        <relativePath/>
    </parent>

    <groupId>com.biz</groupId>
    <artifactId>order-service</artifactId>
    <version>1.0.0-SNAPSHOT</version>
    <name>order-service</name>

    <properties>
        <java.version>21</java.version>
    </properties>

    <!-- 第一步：引入 core-bom 鎖定中台基礎設施版本 -->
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

    <!-- 第二步：依業務垂直切片按需引入模組（無須宣告 version） -->
    <dependencies>
        <!-- 1. 純 Java 領域事件、ApiResponse 與 UserContextHolderPort -->
        <dependency>
            <groupId>com.infra</groupId>
            <artifactId>core-common</artifactId>
        </dependency>

        <!-- 2. JPA 自動審計與 BaseEntity、BaseRepository -->
        <dependency>
            <groupId>com.infra</groupId>
            <artifactId>core-starter-jpa</artifactId>
        </dependency>

        <!-- 3. Kafka 領域事件與常規訊息雙發布器 -->
        <dependency>
            <groupId>com.infra</groupId>
            <artifactId>core-starter-kafka</artifactId>
        </dependency>

        <!-- Spring Boot Web -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>
    </dependencies>

</project>
```

---

## 六、實戰檢驗與命令列驗證

完成配置後，於下游業務專案目錄中執行以下命令驗證：

### 1. 解析並下載所有依賴
```bash
mvn dependency:resolve
```

### 2. 強制更新最新 Snapshot 快照（常用於聯調期間）
因 Snapshot 是動態覆蓋的，若其他同仁剛推送了底層模組代碼，本機可加上 `-U` 參數強制向 Nexus 拉取最新時間戳版本：
```bash
mvn clean compile -U
```

### 3. 查看依賴樹結構確認來源
```bash
mvn dependency:tree -Dincludes=com.infra:*
```
**預期控制台輸出：**
```text
[INFO] --- dependency:3.6.1:tree (default-cli) @ order-service ---
[INFO] com.biz:order-service:jar:1.0.0-SNAPSHOT
[INFO] +- com.infra:core-common:jar:1.0.0-20261128.133008-1:compile
[INFO] +- com.infra:core-starter-jpa:jar:1.0.0-20261128.133008-1:compile
[INFO] \- com.infra:core-starter-kafka:jar:1.0.0-20261128.133008-1:compile
```

---

## 七、常見異常與故障排查速查表（FAQ）

| # | 異常現象 | 根本原因 (Root Cause) | 具體解決方案 |
| :--- | :--- | :--- | :--- |
| **1** | **找不到快照依賴**<br>`Could not find artifact com.infra:core-bom:pom:1.0.0-SNAPSHOT` | Maven 預設關閉快照版下載，未開啟 `<snapshots><enabled>true</enabled></snapshots>`。 | 依本手冊「第三章」在 `settings.xml` 或 `pom.xml` 的 `<repositories>` 中加入 `<snapshots><enabled>true</enabled></snapshots>`。 |
| **2** | **拉取不到最新底層代碼**<br>明明 CI 已成功發布，本地卻仍跑舊邏輯 | 本地 Maven 快取了當日的舊 Snapshot 快照檔案。 | 執行 `mvn clean compile -U`，強制觸發 Nexus 遠端時間戳檢查並覆蓋本地 `.m2` 快取。 |
| **3** | **連線逾時或拒絕連線**<br>`Failed to connect to localhost port 8081: Connection refused` | 宿主機 Docker 容器 `infra-nexus` 停止運行或本機防火牆阻擋 8081 端口。 | 執行 `docker ps` 確認 `infra-nexus` 處於 healthy 狀態，或瀏覽器開啟 `http://localhost:8081` 驗證。 |
| **4** | **認證失敗**<br>`401 Unauthorized` | Nexus 關閉了 Anonymous 匿名存取，但 `settings.xml` 未配置 `<server>` 帳密。 | 在 `settings.xml` 的 `<servers>` 中新增 `<server>` 區塊，填入 `ci-deployer` 與對應密碼。 |
| **5** | **正式版與快照版切換疑問**<br>何時該改成 `1.0.0` 正式版？ | 開發階段統一使用 `1.0.0-SNAPSHOT`；當架構審查通過並在 GitLab 建立正式 Release Tag（如 `v1.0.0`）後，下游始可切換至 `1.0.0` 正式版號。 | 開發聯調期間使用 `1.0.0-SNAPSHOT`；上線前夕將下游 `core-bom` 的 version 改為正式版號 `1.0.0`。 |
