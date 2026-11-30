# core-module (Java 底層共用核心庫)

本專案為獨立的 Java 基礎底層模組，專為發布至 **Nexus 私有儲存庫 (Maven)** 設計，基於 **Spring Boot 4.1.0 + Maven + JPA + Kafka** 建置。

---

## 模組特色與核心功能

1. **Spring Boot 4.1.0 + Java 21**
   - 採用 Spring Boot 4.1.0 與 Java 21，完全契合基礎架構 CI/CD 容器環境 (`maven:3.9-eclipse-temurin-21`)。
2. **乾淨的基礎套件結構**
   - 根套件目錄為 `com.infra`，便於未來各項底層基礎設施（如 JPA, Kafka, Security, Core Utilities）的擴充。
3. **Nexus 私庫發布機制 (Maven Distribution Management)**
   - 預設配置發布至 Nexus 3 `maven-releases` 與 `maven-snapshots` 倉庫。
   - 配置 `maven-source-plugin` 與 `maven-javadoc-plugin`，發布時一併上傳原始碼與 API 文件。
   - 配置 `spring-boot-maven-plugin` 的 `<classifier>exec</classifier>`，確保產出的既有一般供微服務依賴的 Library JAR，也能產出可獨立執行的 Executable JAR。

---

## 專案結構

```
core-module/
├── pom.xml                                    # Maven 專案設定檔 (Spring Boot 4.1.0 + JPA + Kafka + Nexus)
├── settings.xml                               # Nexus 倉庫認證與 Mirror 配置
└── src/
    ├── main/
    │   ├── java/com/infra/
    │   │   └── InfraApplication.java          # 啟動類別 (位於 com.infra)
    │   └── resources/
    │       └── application.yml                # 設定檔 (H2/MySQL/Kafka)
    └── test/
        ├── java/com/infra/
        │   └── InfraApplicationTests.java     # 測試類別
        └── resources/
            └── application-test.yml
```

---

## 如何發布至 Nexus 私庫 (Maven Deploy)

### 步驟 1：確認 Nexus 服務
Nexus 服務由 `D:\桌面\中間件\infra` (或本專案 `docker-compose/docker-compose.yml`) 提供：
- 本地存取網址：`http://localhost:8081`
- 容器網路位址：`http://infra-nexus:8081` (由 `infra_devops_net` 提供)

### 步驟 2：本機發布指令
在 `core-module` 目錄下執行：

```bash
cd d:\桌面\MonoRepository\infra-project\core-module
mvn clean deploy --settings settings.xml -DskipTests
```

### 步驟 3：GitLab CI/CD 容器發布指令
在 GitLab Runner 容器內執行時（自動讀取 CI/CD Variables 中的 NEXUS_USER 與 NEXUS_PASSWORD）：

```bash
mvn clean deploy --settings settings.xml -DskipTests
```

---

## 其他專案如何引用本共用庫

在其他微服務的 `pom.xml` 中引入：

```xml
<dependency>
    <groupId>com.infra</groupId>
    <artifactId>core-module</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```
