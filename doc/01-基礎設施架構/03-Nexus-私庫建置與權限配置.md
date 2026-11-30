# Nexus 3 私庫建置與權限配置指南

> 本文件轉自原始文件 `Nexus 建置文件.docx`，詳細記錄 Nexus 初始化、倉庫類型、CI 專用部署帳號建立與內外網端點對照。

---

## 一、初始密碼取得與 Setup Wizard

### 1. 查看初始隨機密碼
確認 `infra-nexus` 容器啟動約 1～2 分鐘後，執行：

```bash
docker exec infra-nexus cat /nexus-data/admin.password
```

### 2. 登入並完成初始化精靈
1. 瀏覽器開啟 [http://localhost:8081](http://localhost:8081)，右上角點擊 **Sign in**。
2. 帳號輸入 `admin`，密碼貼上剛才取得的 UUID。
3. **New Password**：設定新密碼（例如 `admin123`）。
4. **Configure Anonymous Access**：選擇 **Disable anonymous access**（關閉匿名存取，防止企業內部底層包外洩）。

---

## 二、Nexus 預設 Maven 倉庫結構

進入左側齒輪（**Server administration and configuration**）$\rightarrow$ **Repository** $\rightarrow$ **Repositories**：

| 倉庫名稱 | 類型 (Type) | 用途與策略 |
| :--- | :--- | :--- |
| **`maven-releases`** | hosted（本地託管） | 存放正式版底層包（版本號無 `-SNAPSHOT`）。策略設為 **Disable redeploy**（禁止覆蓋同版號，確保建置可重現）。 |
| **`maven-snapshots`** | hosted（本地託管） | 存放開發測試版（版本號帶 `-SNAPSHOT`）。策略設為 **Allow redeploy**（允許每次 CI Push 覆蓋更新）。 |
| **`maven-central`** | proxy（代理快取） | 代理官方 Maven Central (`https://repo1.maven.org/maven2/`)，自動快取外部第三方依賴。 |
| **`maven-public`** | group（聚合群組） | 聚合 releases, snapshots, central 為單一入口。各專案只需在 `settings.xml` 指向此位址即可抓取全部套件。 |

---

## 三、建立 GitLab CI 專用發布帳號 (最小權限原則)

避免在 CI/CD 中直接暴露 `admin` 帳密，需建立專用的發布身分：

### 1. 建立角色 (`maven-deploy-role`)
進入 **Security** $\rightarrow$ **Roles** $\rightarrow$ **Create role**（Nexus role）：
- **Role ID / Role Name**：`maven-deploy-role`
- **Privileges 權限列表**：
  - `nx-repository-view-maven2-*-read`（讀取下載所有 Maven 倉庫）
  - `nx-repository-view-maven2-*-browse`（瀏覽目錄索引）
  - `nx-repository-view-maven2-maven-releases-add`（上傳正式版）
  - `nx-repository-view-maven2-maven-snapshots-add`（上傳快照版）
  - `nx-repository-view-maven2-maven-snapshots-edit`（覆蓋更新快照版）

### 2. 建立使用者 (`ci-deployer`)
進入 **Security** $\rightarrow$ **Users** $\rightarrow$ **Create local user**：
- **ID**：`ci-deployer`
- **First / Last Name / Email**：`CI` / `Deployer` / `ci@local.dev`
- **Password**：設定專用發布密碼（`password123`，後續設定於 GitLab Variables 與 settings.xml）
- **Roles**：賦予剛才建立的 `maven-deploy-role`。

---

## 四、內外網端點網址對照

| 用途 | 本機開發端點 (Windows Host) | GitLab Runner / CI 容器內部網路端點 (`infra_devops_net`) |
| :--- | :--- | :--- |
| **正式版發布 (Releases)** | `http://localhost:8081/repository/maven-releases/` | `http://infra-nexus:8081/repository/maven-releases/` |
| **快照版發布 (Snapshots)** | `http://localhost:8081/repository/maven-snapshots/` | `http://infra-nexus:8081/repository/maven-snapshots/` |
| **依賴拉取 (Public Group)** | `http://localhost:8081/repository/maven-public/` | `http://infra-nexus:8081/repository/maven-public/` |
