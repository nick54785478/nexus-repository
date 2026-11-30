# 建立 dev 分支並設為預設主分支操作指南 (core-module)

本文件說明如何為底層共用庫專案（`core-module`）建立 `dev` 分支，並將其設定為 GitLab 專案的**預設分支（Default Branch）**。

- **GitLab 專案網址**：[http://localhost:8888/infra-group/core-module](http://localhost:8888/infra-group/core-module)
- **Git 倉庫位址**：`http://localhost:8888/infra-group/core-module.git`

---

## 為什麼要將 `dev` 設為預設分支？

在標準的 Git Flow 與我們的 CI/CD 架構中：
1. **日常開發與快照發布**：團隊成員主要基於 `dev` 分支進行功能開發與合併。依據 [core-module/.gitlab-ci.yml](file:///d:/桌面/MonoRepository/infra-project/core-module/.gitlab-ci.yml)，每次推送至 `dev` 分支時，會自動觸發單元測試、SonarQube 代碼品質掃描，並自動編譯發布 **`-SNAPSHOT`（快照版）** 至 Nexus 私庫。
2. **預設分支體驗**：將 `dev` 設為預設分支後，團隊成員 Clone 專案時預設切換至 `dev`，GitLab 建立 Merge Request 時也會預設以 `dev` 作為目標分支。
3. **正式發布保護**：`main` 分支僅用於穩定版本歸檔，並透過推送 Tag（如 `v1.0.0`）觸發正式 Release 發布，避免未經驗證的程式碼直接進入生產分支。

---

## 操作流程一覽

```mermaid
flowchart TD
    Step1["步驟 1：進入本地 core-module 目錄並初始化 Git"] --> Step2["步驟 2：切換至 dev 分支並提交程式碼"]
    Step2 --> Step3["步驟 3：關聯遠端 core-module.git 並推送至 dev"]
    Step3 --> Step4["步驟 4：至 GitLab Web 介面將 dev 設為預設分支"]
    Step4 --> Step5["步驟 5：驗證 CI/CD 流水線自動執行"]
```

---

## 詳細操作步驟

### 步驟 1：本機 `core-module` 初始化並建立 `dev` 分支

在終端機（PowerShell / Bash）中，進入 `core-module` 專案目錄執行：

```bash
cd d:\桌面\MonoRepository\infra-project\core-module

# 初始化 Git 倉庫
git init

# 建立並切換至 dev 分支
git branch -M dev
```

---

### 步驟 2：加入專案檔案並建立 Commit

```bash
# 加入所有檔案 (pom.xml, settings.xml, .gitlab-ci.yml, src/ 等)
git add .

# 排除 target 產出物 (若有)
git commit -m "feat: initial commit for core-module with GitLab CI/CD"
```

---

### 步驟 3：關聯遠端倉庫並推送至 `dev` 分支

```bash
# 關聯遠端 GitLab 倉庫
git remote add origin http://localhost:8888/infra-group/core-module.git

# 推送 dev 分支至遠端 (覆蓋線上初始的 README)
git push -u origin dev --force
```

> **驗證**：終端機輸出類似 `* [new branch] dev -> dev` 即表示成功推送到 GitLab。

---

### 步驟 4：在 GitLab Web 介面將 `dev` 設為預設分支

1. 開啟瀏覽器進入專案主頁：
   👉 [http://localhost:8888/infra-group/core-module](http://localhost:8888/infra-group/core-module)
2. 在左側側邊欄最下方，依序點擊：
   **Settings**（齒輪圖示） $\rightarrow$ **Repository**。
3. 找到第一個區塊 **Branch defaults**，點擊右側的 **Expand** 展開。
4. 在 **Default branch** 下拉選單中：
   將原本的 `main`（或當前預設）切換選取為 **`dev`**。
5. 點擊 **Save changes** 儲存變更。

---

## 驗證方式

1. **Web 介面驗證**：回到專案首頁 [http://localhost:8888/infra-group/core-module](http://localhost:8888/infra-group/core-module)，頁面頂部的分支下拉選單預設顯示為 **`dev`**。
2. **CI/CD 流水線驗證**：點擊左側選單 **Build $\rightarrow$ Pipelines**，確認已觸發流水線，依序執行：
   - 🟢 `build-and-test`（單元測試）
   - 🟢 `sonarqube-check`（代碼品質檢測）
   - 🟢 `deploy-snapshot`（自動發布 SNAPSHOT 至 Nexus 私庫）
