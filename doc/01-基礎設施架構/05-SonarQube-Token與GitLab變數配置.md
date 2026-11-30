# SonarQube Token 與 GitLab CI/CD 變數配置

> 本文件轉自原始文件 `GitLab CI 配置 SonarQube.docx`，記錄靜態代碼掃描 Token 產生與 GitLab 全域環境變數設置。

---

## 一、登入 SonarQube 並產生 Global Analysis Token

1. 登入 [http://localhost:9000](http://localhost:9000)（預設 `admin / admin`，首次登入需修改密碼）。
2. 點擊右上角個人頭像 $\rightarrow$ **My Account** $\rightarrow$ 切換至 **Security** 分頁。
3. 在 **Generate Tokens** 區塊填寫：
   - **Name**：`gitlab-ci-scanner`
   - **Type**：選擇 **Global Analysis Token**（全專案共用，未來所有 Java 底層專案皆可通用掃描）。
   - **Expires in**：選擇 **No expiration**。
4. 點擊 **Generate**，立即複製以 `sqa_` 開頭的 Token 字串（離開催面後將無法再次檢視明文）。

---

## 二、在 GitLab 設定 CI/CD Variables

建議設定在 **Group（群組）層級** 或 **Admin 全域層級**，讓所有專案自動繼承，無需個別設定：

- **路徑**：進入目標 Group/Project $\rightarrow$ 左側選單 **Settings** $\rightarrow$ **CI/CD** $\rightarrow$ 展開 **Variables**。
- 點擊 **Add variable**，依序新增以下環境變數：

| Variable Key | 範例值 | 旗標設定 (Flags) | 用途說明 |
| :--- | :--- | :--- | :--- |
| **`SONAR_TOKEN`** | `sqa_d333cef38939e338e9...` | • Masked: **勾選**<br>• Protect: **取消勾選** | SonarQube 掃描認證 Token |
| **`SONAR_HOST_URL`** | `http://infra-sonarqube:9000` | • Protect: **取消勾選** | 容器內部的 SonarQube 位址 |
| **`NEXUS_USER`** | `ci-deployer` (或 `admin`) | • Protect: **取消勾選** | Nexus 私庫發布帳號 |
| **`NEXUS_PASSWORD`** | `password123` | • Masked: **勾選**<br>• Protect: **取消勾選** | Nexus 私庫發布密碼 |

> **重要觀念：為何務必「取消勾選 Protect variable」？**
> GitLab 預設會勾選 *Protect variable*，這會導致只有受保護分支（通常只有 `main`）能讀取到該變數。開發過程中若推送程式碼至 `dev` 或 `feature/*` 分支，該變數會變成空值，導致 Sonar 掃描或 Snapshot 部署出現 401 Unauthorized 失敗！
