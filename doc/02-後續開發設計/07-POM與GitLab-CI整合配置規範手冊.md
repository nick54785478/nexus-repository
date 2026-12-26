# Java 個人 SDK (`blcpgt-infra-sdk`) POM 與 GitLab CI/CD 整合配置規範手冊

本文件針對個人微服務基礎設施多模組 SDK（`blcpgt-infra-sdk`），詳細解構 **`pom.xml`**、**`settings.xml`** 與 **`.gitlab-ci.yml`** 的整體設計理念、參數意義與互動機制，作為後續新增子模組或維護其他微服務的標準範本。

---

## 一、核心設計思維：業務微服務 vs 基礎設施 SDK (Library)

在一般的業務微服務（如 `demo-service`、`order-service`）中，建置目標通常是產出一個「可直接以 `java -jar` 執行的 Fat JAR」；但**基礎設施 SDK（如 `blcpgt-infra-sdk`）**的目標是**「讓其他微服務透過 Maven Dependency 按需個別引入其介面與自動裝配實作」**。

因此在 POM 與 CI 設定上有以下三大核心差異：
1. **禁用 Fat JAR 打包**：必須關閉 Spring Boot 的 `repackage`，否則產出的 JAR 內部結構會被 Spring Boot 特殊類加載器重構，導致下游微服務找不到 Class。
2. **附加源碼與文件**：發布到 Nexus 時必須一併上傳 `-sources.jar` 與 `-javadoc.jar`，讓團隊在 IDE 中能直接按 `F3` 閱讀源碼與註解。
3. **無憑證洩漏風險**：`settings.xml` 嚴禁寫死帳號密碼，統一透過 GitLab CI/CD Variables 動態環境變數注入。

---

## 二、`pom.xml` 完整架構解析

完整檔案位於 [blcpgt-infra-sdk/pom.xml](../../blcpgt-infra-sdk/pom.xml)。

### 1. 專案版本號規範 (`<version>`)
```xml
<groupId>com.blcpgt.sdk</groupId>
<artifactId>blcpgt-infra-sdk</artifactId>
<version>1.0.0-SNAPSHOT</version>
<packaging>pom</packaging>
```
- **開發與迭代期**：版號後綴必須帶有 `-SNAPSHOT`（快照版）。發布時 Maven 會自動將其派發至 Nexus 的 `maven-snapshots` 倉庫，允許 CI 每次 Push 覆蓋更新。
- **正式發布期**：將版號改為正式版（例如 `1.0.0`），發布時 Maven 會導向 `maven-releases` 倉庫，此倉庫設有 `Disable redeploy`，確保版本不可竄改與建置可重現。

### 2. 環境與屬性定義 (`<properties>`)
```xml
<properties>
    <java.version>21</java.version>
    <maven.compiler.source>21</maven.compiler.source>
    <maven.compiler.target>21</maven.compiler.target>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    
    <!-- SonarQube 內部連線位址 (Docker 網路 infra_devops_net 端點) -->
    <sonar.host.url>http://infra-sonarqube:9000</sonar.host.url>
    <!-- Nexus 私庫位址 (預設容器網路端點) -->
    <nexus.url>http://infra-nexus:8081</nexus.url>
</properties>
```
- **Java 21**：與 GitLab Runner 的 `maven:3.9-eclipse-temurin-21` 鏡像原生對齊。
- **`sonar.host.url`**：指定 SonarQube 在 Docker 容器網路中的域名，CI 執行掃描時無需在命令行傳入冗長 URL。

### 3. Nexus 發布目標路由 (`<distributionManagement>`)
```xml
<distributionManagement>
    <repository>
        <id>nexus-releases</id>
        <name>Nexus Release Repository</name>
        <url>http://infra-nexus:8081/repository/maven-releases/</url>
    </repository>
    <snapshotRepository>
        <id>nexus-snapshots</id>
        <name>Nexus Snapshot Repository</name>
        <url>http://infra-nexus:8081/repository/maven-snapshots/</url>
    </snapshotRepository>
</distributionManagement>
```
- **關鍵關聯**：這裡的 `<id>`（`nexus-releases` 與 `nexus-snapshots`）必須與 `settings.xml` 中的 `<server><id>` **完全一模一樣**，否則執行 `mvn deploy` 時會拋出 `401 Unauthorized`。

### 4. 建置外掛 (Build Plugins)
```xml
<build>
    <plugins>
        <!-- 1. 自動附加源碼 JAR -->
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-source-plugin</artifactId>
            <executions>
                <execution>
                    <id>attach-sources</id>
                    <goals><goal>jar</goal></goals>
                </execution>
            </executions>
        </plugin>

        <!-- 2. 自動附加 Javadoc JAR -->
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-javadoc-plugin</artifactId>
            <executions>
                <execution>
                    <id>attach-javadocs</id>
                    <goals><goal>jar</goal></goals>
                </execution>
            </executions>
        </plugin>

        <!-- 3. 跳過 Spring Boot Fat JAR 打包 (最關鍵！) -->
        <plugin>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-maven-plugin</artifactId>
            <configuration>
                <skip>true</skip>
            </configuration>
        </plugin>
    </plugins>
</build>
```

---

## 三、Starter 自動裝配機制：微服務引入依賴後「自動生效」的關鍵

在傳統 Java 庫中，如果你在 `pom.xml` 引入了一個 JAR，Spring 並不會知道要去註冊裡面的 Bean，除非下游專案在 `@ComponentScan` 顯式加上套件路徑（例如 `com.blcpgt.sdk`）或手動使用 `@Import`。但這會**嚴重破壞微服務的封裝性與侵入業務代碼**。

在 Spring Boot 3.x / 4.x 架構中，**實現「零配置、開箱即用」的核心，正是 `AutoConfiguration.imports`！**

### 1. 「Maven 依賴」與「Spring 容器載入」的二階段分工

```mermaid
flowchart TD
    subgraph MavenStage ["階段 1：Maven 編譯與打包期 Classpath 存在"]
        DownstreamPom["下游微服務 pom.xml<br/>blcpgt-infra-starter-rabbitmq"]
        MavenRepo["Nexus 私庫下載 JAR<br/>放入專案 Classpath"]
        DownstreamPom --> MavenRepo
    end

    subgraph SpringSPI ["階段 2：Spring Boot 啟動期 SPI 服務發現"]
        BootApp["下游啟動類 @SpringBootApplication<br/>(觸發 @EnableAutoConfiguration)"]
        ScanImports["AutoConfigurationLoader 自動掃描所有 JAR 內部：<br/>META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports"]
        LoadClass["讀取檔案內容取得完整類路徑：<br/>com.blcpgt.sdk.rabbitmq.config.RabbitSdkAutoConfiguration"]
        BootApp --> ScanImports
        ScanImports --> LoadClass
    end

    subgraph ConditionalCheck ["階段 3：條件化裝配 Conditional Evaluation"]
        CheckClass["檢查 @ConditionalOnClass(RabbitTemplate.class)"]
        CheckProperty["檢查 @ConditionalOnProperty(blcpgt.rabbitmq.enabled)"]
        CheckBean["檢查 @ConditionalOnMissingBean"]
        InstantiateBean["向 Spring 容器註冊預設實作 Bean"]
        
        LoadClass --> CheckClass
        CheckClass --> CheckProperty
        CheckProperty --> CheckBean
        CheckBean --> InstantiateBean
    end

    MavenRepo -.-> BootApp
```

### 2. 核心檔案定義規範 (`AutoConfiguration.imports`)
以 `blcpgt-infra-starter-rabbitmq` 為例，該檔案必須置於：
`src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`

檔案內容僅需一行完整的類別全路徑：
```text
com.blcpgt.sdk.rabbitmq.config.RabbitStarterAutoConfiguration
```

### 3. Spring Boot 版本演進差異 (避坑關鍵)
| Spring Boot 版本 | 自動裝配宣告位置 | 格式規範 | 狀態 |
| :--- | :--- | :--- | :--- |
| **Spring Boot 1.x ~ 2.6** | `META-INF/spring.factories` | `org.springframework.boot.autoconfigure.EnableAutoConfiguration=\`<br>`com.xxx.MyAutoConfiguration` | ❌ 已於 3.x 徹底廢棄 |
| **Spring Boot 2.7+ / 3.x / 4.x** | **`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`** | 每行一個配置類的完整包路徑（無需 Key=Value） | **✅ 目前唯一標準規範** |

> [!IMPORTANT]
> **Starter 開發鐵律**：
> 凡是標註 `@AutoConfiguration` 的配置類，**必須在該模組的 `AutoConfiguration.imports` 檔案中登記**。
> 若遺漏此檔案，即便下游微服務在 `pom.xml` 成功拉取了 JAR 包，Spring 容器啟動時也不會加載任何適配器與 Bean！

---

## 四、`settings.xml` 安全認證與鏡像加速

完整檔案位於 [blcpgt-infra-sdk/settings.xml](../../blcpgt-infra-sdk/settings.xml)。

```xml
<?xml version="1.0" encoding="UTF-8"?>
<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
          xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.0.0 http://maven.apache.org/xsd/settings-1.0.0.xsd">

    <!-- 認證綁定：透過環境變數動態讀取 GitLab CI/CD Variables -->
    <servers>
        <server>
            <id>nexus-releases</id>
            <username>${env.NEXUS_USER}</username>
            <password>${env.NEXUS_PASSWORD}</password>
        </server>
        <server>
            <id>nexus-snapshots</id>
            <username>${env.NEXUS_USER}</username>
            <password>${env.NEXUS_PASSWORD}</password>
        </server>
        <server>
            <id>nexus-public</id>
            <username>${env.NEXUS_USER}</username>
            <password>${env.NEXUS_PASSWORD}</password>
        </server>
    </servers>

    <!-- 統一鏡像：所有依賴下載強制走 Nexus 容器端點快取 -->
    <mirrors>
        <mirror>
            <id>nexus-public</id>
            <mirrorOf>*</mirrorOf>
            <name>Infra Nexus Public Group</name>
            <url>http://infra-nexus:8081/repository/maven-public/</url>
        </mirror>
    </mirrors>
</settings>
```

### 設計要點：
1. **憑證脫敏**：使用 `${env.NEXUS_USER}` 與 `${env.NEXUS_PASSWORD}` 取代寫死密碼，確保原始碼推送到任何公開/內部倉庫都不會洩漏管理員帳密。
2. **`<mirrorOf>*</mirrorOf>`**：將本機與外部所有倉庫請求攔截，全部轉由 Nexus 的 `maven-public` 統一處理。若 Nexus 已經代理過 Spring Boot 與 Apache 相關依賴，將直接從本地磁碟回傳，建置時間從幾分鐘縮短至數秒。

---

## 五、`.gitlab-ci.yml` CI/CD 流程規劃

完整檔案位於 [blcpgt-infra-sdk/.gitlab-ci.yml](../../blcpgt-infra-sdk/.gitlab-ci.yml)。

```yaml
image: maven:3.9-eclipse-temurin-21

variables:
  MAVEN_OPTS: "-Dmaven.repo.local=/root/.m2/repository"
  MAVEN_CLI_OPTS: "-s settings.xml --batch-mode --errors --fail-at-end"
  SONAR_USER_HOME: "${CI_PROJECT_DIR}/.sonar"
  GIT_DEPTH: "0"

stages:
  - test
  - quality
  - deploy

cache:
  key: "${CI_COMMIT_REF_SLUG}"
  paths:
    - .sonar/cache

# 階段 1：編譯與執行單元測試
build-and-test:
  stage: test
  script:
    - mvn $MAVEN_CLI_OPTS clean test
  artifacts:
    when: always
    paths:
      - "**/target/classes/"
      - "**/target/test-classes/"
      - "**/target/surefire-reports/"
      - "**/target/site/jacoco/"
      - "**/target/jacoco.exec"
    expire_in: 1 day

# 階段 2：SonarQube 程式碼品質掃描
sonarqube-check:
  stage: quality
  needs: ["build-and-test"]
  script:
    - >-
      mvn $MAVEN_CLI_OPTS org.sonarsource.scanner.maven:sonar-maven-plugin:sonar
      -Dsonar.host.url="${SONAR_HOST_URL:-http://infra-sonarqube:9000}"
      -Dsonar.token="${SONAR_TOKEN}"
      -Dsonar.login="${SONAR_TOKEN}"
      -Dsonar.qualitygate.wait=true
  rules:
    - if: $CI_COMMIT_BRANCH == "main" || $CI_COMMIT_BRANCH == "develop" || $CI_COMMIT_BRANCH == "dev"
    - if: $CI_COMMIT_TAG

# 階段 3A：develop/dev 分支自動發布 SNAPSHOT 快照版
deploy-snapshot:
  stage: deploy
  needs: ["sonarqube-check"]
  script:
    - mvn $MAVEN_CLI_OPTS deploy -DskipTests -Dspring-boot.repackage.skip=true
  rules:
    - if: $CI_COMMIT_BRANCH == "develop" || $CI_COMMIT_BRANCH == "dev"

# 階段 3B：推送 Git Tag (如 v1.0.0) 時發布正式 Release 版
deploy-release:
  stage: deploy
  needs: ["sonarqube-check"]
  script:
    - |
      if grep -q "<version>.*-SNAPSHOT</version>" pom.xml; then
        echo "錯誤：建立正式 Tag ($CI_COMMIT_TAG) 時，pom.xml 版號不可包含 -SNAPSHOT！"
        exit 1
      fi
    - mvn $MAVEN_CLI_OPTS deploy -DskipTests -Dspring-boot.repackage.skip=true
  rules:
    - if: $CI_COMMIT_TAG =~ /^v\d+\.\d+\.\d+$/
```

### 關鍵指令參數說明：
- `org.sonarsource.scanner.maven:sonar-maven-plugin:sonar`：採用完整外掛座標調用，避免 Maven 找不到前綴報錯。
- `-Dspring-boot.repackage.skip=true`：靜態分析只需產生 `.class` 檔，跳過打包階段。
- `-Dsonar.token` 與 `-Dsonar.login`：雙相容參數，支援不同版本的 Sonar Scanner。
- `mvn clean deploy --settings settings.xml -DskipTests`：直接套用專案同層的 `settings.xml`，動態注入環境變數將產出的 JAR、Sources JAR 與 Javadoc JAR 上傳至 Nexus。

---

## 六、GitLab CI/CD Variables 必備清單

請在 GitLab 的 **Settings $\rightarrow$ CI/CD $\rightarrow$ Variables** 中建立以下變數：

| Variable Key | 建議值 | Masked | Protected | 備註說明 |
| :--- | :--- | :---: | :---: | :--- |
| `SONAR_TOKEN` | `sqa_xxxxxxxxxxxxxxxxxxxx` | **是** | **否** | SonarQube Global Analysis Token |
| `SONAR_HOST_URL` | `http://infra-sonarqube:9000` | 否 | **否** | 容器內部 SonarQube 網址 |
| `NEXUS_USER` | `ci-deployer` (或 `admin`) | 否 | **否** | Nexus 上傳使用者帳號 |
| `NEXUS_PASSWORD` | `你的密碼` | **是** | **否** | Nexus 上傳使用者密碼 |

> **核心提示**：所有變數的 **Protected 必須取消勾選**，否則在 `dev` 或 `feature/*` 分支觸發 CI 時，變數會變成空值導致認證失敗。

---

## 七、本機開發者調試指南 (Local Development)

如果開發者想在 Windows 宿主機（非 Docker 容器內）執行 `mvn clean deploy`：

1. **Hosts 域名映射**：在 `C:\Windows\System32\drivers\etc\hosts` 加上一行：
   ```text
   127.0.0.1  infra-nexus
   ```
2. **在 PowerShell 設定暫時環境變數**：
   ```powershell
   $env:NEXUS_USER="admin"
   $env:NEXUS_PASSWORD="你的密碼"
   ```
3. **執行發布**：
   ```powershell
   cd d:\桌面\MonoRepository\infra-project\blcpgt-infra-sdk
   mvn clean deploy --settings settings.xml -DskipTests
   ```
   如此一來，本機環境與 GitLab CI 容器環境即可共用同一套 `pom.xml` 與 `settings.xml`，達到 100% 的環境一致性。
