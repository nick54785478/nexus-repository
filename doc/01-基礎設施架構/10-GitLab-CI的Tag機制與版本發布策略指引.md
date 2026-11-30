# GitLab CI 的 Tag 機制與版本發布策略指引

本手冊針對 GitLab CI/CD 中的 **「Git 版本標籤 (Git Tag)」** 與 **「Runner 任務標籤 (Runner Tag)」** 進行完整解析，並提供日常快照與正式版本的標準發布操作指南。

---

## 一、核心概念：兩種截然不同的「Tag」

在 GitLab CI/CD 的體系中，常容易混淆兩種「Tag」：

| 類型 | 名稱 | 作用層面 | 在本專案中是否需要？ |
| :--- | :--- | :--- | :---: |
| **類型 1** | **Git 版本標籤**<br>(`git tag v1.0.0`) | 代碼版本控制<br>(Git Repository) | **正式發布 Release 版時需要**<br>日常快照版（SNAPSHOT）不需要 |
| **類型 2** | **GitLab Runner 標籤**<br>(`.gitlab-ci.yml` 的 `tags`) | 任務派發與調度<br>(CI/CD Runner) | **完全不需要填寫**<br>(已開啟 `Run untagged jobs`) |

---

## 二、解析 1：Git 版本標籤（版本發布觸發器）

在 [.gitlab-ci.yml](file:///d:/桌面/MonoRepository/infra-project/core-module/.gitlab-ci.yml) 中，我們設計了雙軌制發布策略：

```mermaid
flowchart TD
    subgraph DevFlow ["日常開發迭代軌道"]
        PushDev["git push origin dev"] --> SnapshotJob["deploy-snapshot 任務"]
        SnapshotJob --> NexusSnap["Nexus: maven-snapshots\n(例如 1.0.0-SNAPSHOT)"]
    end

    subgraph ReleaseFlow ["穩定正式發布軌道"]
        PushTag["git push origin v1.0.0"] --> ReleaseJob["deploy-release 任務"]
        ReleaseJob --> NexusRel["Nexus: maven-releases\n(例如 1.0.0)"]
    end
```

### 1. 日常開發：為什麼不用打 Tag？
- **運作機制**：只要在 `dev` 分支執行 `git push origin dev`，就會自動觸發 `deploy-snapshot`。
- **優勢**：
  - 開發期頻繁推送，若每次都要打 Tag 會極為繁瑣。
  - 快照倉庫（`maven-snapshots`）允許**重複覆蓋**，團隊成員只要設定相同版號（如 `1.0.0-SNAPSHOT`），每次編譯都能拿到最新代碼。

### 2. 正式定版：什麼時候才需要打 Tag？
當底層模組完成階段性開發、經過完整測試，需要對外固定版號（不可再被覆蓋）時，才需要打 Git Tag。

- **觸發規則**：
  ```yaml
  deploy-release:
    stage: deploy
    rules:
      - if: $CI_COMMIT_TAG =~ /^v\d+\.\d+\.\d+$/
  ```
  只有符合 `vX.Y.Z` 語意化命名規範的 Tag（例如 `v1.0.0`、`v1.2.3`）才會觸發此任務。

---

## 三、正式版發布（打 Tag）完整操作步驟

當您決定發布正式版本（如 `1.0.0`）時，請依序執行以下標準流程：

### 步驟 1：修改 `pom.xml` 去除 `-SNAPSHOT`
開啟 [core-module/pom.xml](file:///d:/桌面/MonoRepository/infra-project/core-module/pom.xml)，將版本號修改為正式版：
```xml
<!-- 從原本的 1.0.0-SNAPSHOT 改為 1.0.0 -->
<version>1.0.0</version>
```

### 步驟 2：提交代碼並合併至 `main` 分支
```bash
cd d:\桌面\MonoRepository\infra-project\core-module

# 提交版號修改
git add pom.xml
git commit -m "chore: prepare release 1.0.0"

# 合併至 main 分支 (或透過 GitLab Merge Request 合併)
git checkout main
git merge dev
git push origin main
```

### 步驟 3：打上 Git Tag 並推送到遠端
```bash
# 建立帶附註的語意化標籤
git tag -a v1.0.0 -m "release: core-module version 1.0.0"

# 推送標籤至 GitLab
git push origin v1.0.0
```

> **🛡️ 內建安全防護機制**：
> 流水線在執行 `deploy-release` 前，會自動檢查：
> ```bash
> if grep -q "<version>.*-SNAPSHOT</version>" pom.xml; then
>   echo "錯誤：建立正式 Tag 時，pom.xml 版號不可包含 -SNAPSHOT！"
>   exit 1
> fi
> ```
> 若開發者忘記修改 `pom.xml` 就打 Tag，流水線會主動中斷報警，防止快照包誤傳至禁止覆蓋的 Release 倉庫。

---

## 四、解析 2：GitLab Runner 標籤（為什麼不用在 CI 寫 tags）

### 1. 機制原理
在 GitLab 中，每個 Runner 可以被標記一個或多個標籤（如 `docker`、`k8s`、`windows`）。如果在 `.gitlab-ci.yml` 的 Job 加上：
```yaml
build-and-test:
  stage: test
  tags:
    - docker # 只有打上 docker 標籤的 Runner 才會執行
```
那麼 GitLab 就**只會**將任務派發給標籤完全吻合的 Runner。

### 2. 為什麼本專案「不寫 tags」？
- 我們在註冊 `infra-docker-runner` 時，已經啟用了 **`Run untagged jobs`（接收無標籤任務）** 選項。
- **好處**：
  - 專案的 `.gitlab-ci.yml` 不需要寫死任何 `tags`，保持配置最精簡。
  - 避免因開發者誤打錯標籤名稱（如 `docker` 打成 `dockr`），導致任務長期卡在 `Pending` 狀態。

### 3. 未來何時才需要使用 Runner tags？
只有在架構擴充為「多台異質 Runner」時才需要引入，例如：
- 特殊任務需指定實體 GPU 機器（`tags: [gpu]`）。
- 正式環境機密部署需指定專用生產環境 Runner（`tags: [prod-deployer]`）。
- 一般情況下，共用池的 Maven 編譯、測試與發布皆維持無標籤即可。
