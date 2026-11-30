# GitLab 管理與初始化指南

> 本文件轉自原始文件 `GitLab.docx`，記錄 GitLab 首次啟動憑證取得與 Root 密碼重設流程。

---

## 一、首次啟動取得初始密碼

GitLab 首次啟動時會自動生成一組隨機初始密碼（存放在容器內的 `/etc/gitlab/initial_root_password`，該檔案會在 **24 小時後自動刪除**），預設管理員帳號為 `root`。

### 1. 從容器讀取初始密碼
確認 `infra-gitlab` 啟動完成（狀態顯示為 healthy）後，開啟終端機執行：

```bash
docker exec -it infra-gitlab grep 'Password:' /etc/gitlab/initial_root_password
```

### 2. 登入 GitLab Web 介面
- **網址**：[http://localhost:8888](http://localhost:8888)
- **帳號**：`root`
- **密碼**：貼上上述指令取得的密碼。

### 3. 修改 Root 密碼 (建議立即執行)
登入後點擊左上角頭像 $\rightarrow$ **Edit profile** $\rightarrow$ 左側選單 **Password**，輸入當前密碼並自訂新密碼儲存，避免 24 小時後密碼檔被系統自動刪除。

---

## 二、透過命令列強制重設 Root 密碼 (當 initial_root_password 已遺失)

若 `/etc/gitlab/initial_root_password` 已不存在或忘記密碼，可直接透過 Rails Console 進行重設：

### 1. 進入 GitLab Rails Console
```bash
docker exec -it infra-gitlab gitlab-rails console -e production
```
*(載入 Ruby 環境約需 15～30 秒)*

### 2. 查詢並重設密碼
在 `irb(main):001:0>` 提示字元後依序輸入：

```ruby
user = User.find_by(username: 'root')
user.password = '你的新密碼' # 需至少 8 個字元，避免弱密碼
user.save!
exit
```

> **注意事項**：若密碼過於簡單（如連續字母數字），會觸發 `ActiveRecord::RecordInvalid: Validation failed: Password must not contain commonly used combinations`，請設定複雜度較高的密碼。
