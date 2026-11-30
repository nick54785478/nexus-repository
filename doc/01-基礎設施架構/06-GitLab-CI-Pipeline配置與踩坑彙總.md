# GitLab CI Pipeline 配置與常見問題踩坑彙總

> 本文件轉自原始文件 `建立 GitLab CI.docx`，整理完整的 Pipeline 流程、分支規範、Maven 與 Sonar 整合指令及常見錯誤排查表。

---

## 一、標準 Pipeline 設計 (.gitlab-ci.yml)

針對 Java / Maven / Spring Boot 底層模組，標準 `.gitlab-ci.yml` 包含代碼品質檢測與 Nexus 私庫發布階段：

```yaml
stages:
  - sonarqube-check
  - deploy

variables:
  # 快取目錄設置
  SONAR_USER_HOME: "${CI_PROJECT_DIR}/.sonar"
  GIT_DEPTH: "0" # 關閉淺層複製以支援 Sonar Git Blame 歷史追蹤
  MAVEN_OPTS: "-Dmaven.repo.local=.m2/repository"

# 快取機制
cache:
  key: "${CI_COMMIT_REF_SLUG}"
  paths:
    - .sonar/cache
    - .m2/repository

# 1. SonarQube 靜態代碼分析
sonarqube-analysis:
  stage: sonarqube-check
  image: maven:3.9-eclipse-temurin-21
  script:
    - >-
      mvn clean compile
      org.sonarsource.scanner.maven:sonar-maven-plugin:sonar
      -Dspring-boot.repackage.skip=true
      -Dsonar.host.url="${SONAR_HOST_URL:-http://infra-sonarqube:9000}"
      -Dsonar.token="${SONAR_TOKEN}"
      -Dsonar.login="${SONAR_TOKEN}"
      -Dsonar.projectKey="${CI_PROJECT_NAME}"
      -Dsonar.qualitygate.wait=true
  allow_failure: true
  only:
    - main
    - dev

# 2. Nexus 私庫發布
nexus-deploy:
  stage: deploy
  image: maven:3.9-eclipse-temurin-21
  script:
    - mvn clean deploy --settings settings.xml -Pci-nexus -DskipTests
  only:
    - main
    - dev
```

---

## 二、六大常見錯誤與排查踩坑彙總

| # | 階段 / 錯誤現象 | 根本原因 (Root Cause) | 具體解決方案 |
| :- | :--- | :--- | :--- |
| **1** | **網路解析失敗**<br>`Failed to connect to localhost:8888 after 0 ms` | Runner 啟動的暫存建置容器讀取 GitLab 給的外部網址 `localhost:8888`，在容器內部 `localhost` 代表容器自己，無法連回主機。 | 在 Runner 的 `config.toml` 中加入：<br>1. `clone_url = "http://infra-gitlab:8888"`<br>2. `network_mode = "infra_devops_net"` |
| **2** | **Maven 專案結構錯誤**<br>`there is no POM in this directory` | 專案根目錄缺少 `pom.xml`，或在 Windows 下新增檔案時副檔名被隱藏導致檔名變成 `pom.xml.txt`。 | 確認根目錄檔案名稱為標準 `pom.xml`，並透過 Git 推送至對應分支。 |
| **3** | **外掛前綴無法解析**<br>`No plugin found for prefix 'sonar'` | Maven 預設只自動解析官方前綴，無法直接以 `sonar:sonar` 解析第三方外掛。 | 改用完整外掛座標：<br>`org.sonarsource.scanner.maven:sonar-maven-plugin:sonar` |
| **4** | **打包缺少 Main Class**<br>`Execution repackage failed: Unable to find main class` | 底層模組為 library 架構，Spring Boot repackage 找不到可執行的主類別。 | 在編譯或分析指令中加上：<br>`-Dspring-boot.repackage.skip=true` |
| **5** | **伺服器網址格式異常**<br>`Failed to query server version: URI with undefined scheme` | 傳入 `-Dsonar.host.url` 變數為空或缺少 `http://` 協定前綴。 | 在 `.gitlab-ci.yml` 加上預設 fallback：<br>`-Dsonar.host.url="${SONAR_HOST_URL:-http://infra-sonarqube:9000}"` |
| **6** | **權限認證失敗**<br>`You're not authorized to run analysis` | 1. 建立的 Token 屬於 Project Token 且 Key 不相符。<br>2. GitLab 變數勾選了 Protect variable，非保護分支執行時變數為空值。 | 1. 改用 **Global Analysis Token**。<br>2. 取消勾選 **Protect variable**。<br>3. 在命令中補上雙相容參數 `-Dsonar.token` 與 `-Dsonar.login`。 |
