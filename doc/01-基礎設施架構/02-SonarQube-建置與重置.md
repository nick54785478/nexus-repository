# SonarQube 建置與重置指南

> 本文件轉自原始文件 `Sonar Qube.docx`，記錄 SonarQube 的預設認證與異常重置流程。

---

## 一、預設管理員憑證

- **Web UI 網址**：[http://localhost:9000](http://localhost:9000)
- **預設帳號**：`admin`
- **預設密碼**：`admin`

> **注意**：首次使用 `admin / admin` 登入成功後，系統會強制要求修改密碼（例如改為 `admin123`）。

---

## 二、異常修復與重置流程

若輸入 `admin / admin` 提示認證失敗，通常是先前容器啟動中斷導致 PostgreSQL 初始資料損毀。請依以下步驟強制重置：

### 1. 停止容器
```bash
docker-compose down
```

### 2. 清理掛載的資料目錄
刪除本地掛載的 `sonar` 資料夾或 Docker Named Volume（清空損毀的資料庫與快取）：
```powershell
# 若為本地目錄掛載：
Remove-Item -Recurse -Force ./sonar
```

### 3. 重新啟動
```bash
docker-compose up -d
```
等待約 1~2 分鐘後重新開啟 [http://localhost:9000](http://localhost:9000)，即可使用預設 `admin / admin` 登入初始化。
