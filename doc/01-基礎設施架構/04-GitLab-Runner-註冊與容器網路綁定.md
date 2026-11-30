# GitLab Runner 的註冊與容器網路綁定

> 本文件轉自原始文件 `GitLab Runner 的註冊與容器網路綁定.docx`，記錄 Runner 註冊與 `infra_devops_net` 網路及 Maven 快取綁定核心步驟。

---

## 一、在 GitLab 取得 Runner Authentication Token

建議建立全域（Instance）Runner，供所有底層庫與業務微服務共用：

1. 開啟 [http://localhost:8888](http://localhost:8888) $\rightarrow$ 進入 **Admin Area**（右上角扳手圖示）$\rightarrow$ 展開左側 **CI/CD** $\rightarrow$ **Runners**。
2. 點擊 **New instance runner**。
3. **重要設定**：
   - 勾選 **Run untagged jobs**（允許執行未打 Tag 的任務）。
   - Description：填入 `infra-docker-runner`。
4. 點擊 **Create runner**，複製生成的 Authentication Token（格式為 `glrt-xxxxxxxxxxxxxxxxxxxx`）。

---

## 二、在 infra-gitlab-runner 容器執行註冊

開啟終端機，執行非互動式註冊命令：

```bash
docker exec -it infra-gitlab-runner gitlab-runner register \
  --non-interactive \
  --url "http://infra-gitlab:8888" \
  --token "<你的_glrt_TOKEN>" \
  --executor "docker" \
  --docker-image "maven:3.9-eclipse-temurin-21" \
  --description "infra-docker-runner"
```

註冊完成後，回到 GitLab 的 **Admin $\rightarrow$ CI/CD $\rightarrow$ Runners** 重新整理，確認 Runner 狀態顯示為綠色圓點（**Online**）。

---

## 三、修改 config.toml 綁定容器網路、拉取代碼網址與 Maven 依賴快取

預設註冊完成後，必須對 `config.toml` 進行三項關鍵優化：
1. **`clone_url = "http://infra-gitlab:8888"`（至關重要！）**：
   - 預設情況下，GitLab 會傳入外部網址 `http://localhost:8888` 給建置容器拉取代碼，但在 Docker 容器內部 `localhost` 代表容器自身，會引發 `Failed to connect to localhost:8888 after 0 ms: Could not connect to server (exit code 128)` 錯誤。
   - 配置 `clone_url` 強制指示建置容器使用 Docker 內部容器名稱 `infra-gitlab` 拉取代碼。
2. **`network_mode = "infra_devops_net"`**：
   - 將暫存 Maven 建置容器綁定至同一個 Docker 網路，使其能解析並連線至 `infra-gitlab:8888`、`infra-nexus:8081` 與 `infra-sonarqube:9000`。
3. **`volumes = ["/cache", "/root/.m2:/root/.m2"]`**：
   - 掛載本地 Maven 快取目錄，避免每次流水線重複從外網下載全量依賴 JAR，大幅加速建置時間。

### 1. 完整標準 `config.toml` 配置內容
```toml
concurrent = 1
check_interval = 0
shutdown_timeout = 0

[session_server]
  session_timeout = 1800

[[runners]]
  name = "infra-docker-runner"
  url = "http://infra-gitlab:8888"
  clone_url = "http://infra-gitlab:8888"  # <--- 強制指定容器內部 Git 拉取端點
  id = 1
  token = "glrt-UeCYkouixTjuXUZQDIHNOG86MQp0OjEKdToxCw.01.120l7lvq3"
  token_obtained_at = 2026-11-27T03:51:04Z
  token_expires_at = 0001-01-01T00:00:00Z
  executor = "docker"
  [runners.cache]
    MaxUploadedArchiveSize = 0
    [runners.cache.s3]
      AssumeRoleMaxConcurrency = 0
    [runners.cache.gcs]
    [runners.cache.azure]
  [runners.docker]
    tls_verify = false
    image = "maven:3.9-eclipse-temurin-21"
    privileged = false
    disable_entrypoint_overwrite = false
    oom_kill_disable = false
    disable_cache = false
    network_mode = "infra_devops_net"             # <--- 綁定容器網路
    volumes = ["/cache", "/root/.m2:/root/.m2"]   # <--- Maven 依賴快取掛載
    volume_keep = false
    shm_size = 0
    network_mtu = 0
```

### 2. 重啟 Runner 容器生效
```bash
docker restart infra-gitlab-runner
```
重啟後 Runner 即具備直接解析 `http://infra-gitlab:8888` 拉取代碼、存取 `http://infra-nexus:8081` 發布依賴，以及向 `http://infra-sonarqube:9000` 回報掃描結果的完整能力。
