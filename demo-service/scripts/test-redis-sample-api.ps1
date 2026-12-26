<#
.SYNOPSIS
    Redis Sample API 端到端自動化驗證腳本 (涵蓋分散式鎖、高併發秒殺、限流 + JPA 落庫、冪等、熱點快取)
.DESCRIPTION
    針對 demo-service (com.infra.redis) 所有端點執行完整測試，包含：
      1. SDK 裝配與 Watchdog 配置狀態檢查
      2. 分散式鎖 (Watchdog / 固定租約 / 公平鎖) 與雙併發搶鎖 429 逾時實測
      3. 高併發秒殺扣庫存 (無鎖超賣 vs 有鎖零超賣對比 + JPA redis_flash_sale_record 查驗)
      4. 分散式令牌桶限流 (批次 5 次 + 單次連打觸發 429 + JPA redis_rate_limit_record 落庫查驗)
      5. 原子冪等防重送與異常釋放重試驗證
      6. 熱點商品單飛防擊穿純 JSON 快取驗證
.EXAMPLE
    .\demo-service\scripts\test-redis-sample-api.ps1
    .\demo-service\scripts\test-redis-sample-api.ps1 -BaseUrl "http://localhost:8080"
#>
param(
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$ApiBase = "$($BaseUrl.TrimEnd('/'))/api/v1/redis-sample"
$RunTag = Get-Date -Format "HHmmss"
$PassCount = 0
$FailCount = 0

function Write-Section([string]$Title) {
    Write-Host ""
    Write-Host "==============================================================================" -ForegroundColor Cyan
    Write-Host " $Title" -ForegroundColor Cyan
    Write-Host "==============================================================================" -ForegroundColor Cyan
}

function Assert-Condition([bool]$Condition, [string]$Message) {
    if ($Condition) {
        $script:PassCount++
        Write-Host "  [PASS] $Message" -ForegroundColor Green
    } else {
        $script:FailCount++
        Write-Host "  [FAIL] $Message" -ForegroundColor Red
    }
}

function Invoke-Api {
    param(
        [string]$Method,
        [string]$Path,
        [object]$Body = $null,
        [string]$TraceId = "trace-ps-$RunTag"
    )

    $url = "$ApiBase$Path"
    $req = [System.Net.HttpWebRequest]::Create($url)
    $req.Method = $Method
    $req.Accept = "application/json"
    $req.Timeout = 30000
    if (-not [string]::IsNullOrWhiteSpace($TraceId)) {
        $req.Headers.Add("X-Trace-Id", $TraceId)
    }

    if ($null -ne $Body) {
        $json = $Body | ConvertTo-Json -Depth 10 -Compress
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($json)
        $req.ContentType = "application/json; charset=utf-8"
        $req.ContentLength = $bytes.Length
        $reqStream = $req.GetRequestStream()
        $reqStream.Write($bytes, 0, $bytes.Length)
        $reqStream.Close()
    }

    try {
        $resp = $req.GetResponse()
        $statusCode = [int]$resp.StatusCode
        $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        $content = $reader.ReadToEnd()
        $reader.Close()
        $resp.Close()
        $parsed = $null
        try { $parsed = $content | ConvertFrom-Json } catch { }
        return [pscustomobject]@{
            StatusCode = $statusCode
            Body       = $parsed
            Raw        = $content
        }
    } catch [System.Net.WebException] {
        $webResp = $_.Exception.Response
        if ($null -eq $webResp) {
            throw "無法連線至 $url，請確認 demo-service 已啟動（-Dspring.profiles.active=redis）且本機 Redis 運行中。原始錯誤: $($_.Exception.Message)"
        }
        $statusCode = [int]$webResp.StatusCode
        $reader = New-Object System.IO.StreamReader($webResp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        $rawBody = $reader.ReadToEnd()
        $reader.Close()
        $webResp.Close()
        $parsed = $null
        try { $parsed = $rawBody | ConvertFrom-Json } catch { }
        return [pscustomobject]@{
            StatusCode = $statusCode
            Body       = $parsed
            Raw        = $rawBody
        }
    }
}

# ==============================================================================
# Step 1: 查詢 Redis SDK 狀態
# ==============================================================================
Write-Section "1. 查詢 Redis SDK 裝配與 Watchdog 狀態 (GET /status)"
$statusResp = Invoke-Api -Method "GET" -Path "/status" -TraceId "trace-status-$RunTag"
Assert-Condition ($statusResp.StatusCode -eq 200) "HTTP 狀態碼應為 200 (實際: $($statusResp.StatusCode))"
Assert-Condition ($statusResp.Body.data.enabled -eq $true) "blcpgt.redis.enabled 應為 true"
Assert-Condition ($statusResp.Body.data.lockAdapter -like "*RedissonDistributedLockOperatorImpl") "鎖實作應為 RedissonDistributedLockOperatorImpl (實際: $($statusResp.Body.data.lockAdapter))"
Write-Host "  Info: keyPrefix=$($statusResp.Body.data.keyPrefix), watchdogTimeout=$($statusResp.Body.data.lockWatchdogTimeout)" -ForegroundColor Gray

# ==============================================================================
# Step 2: 分散式鎖 (Watchdog / 固定租約 / 公平鎖 + 真實併發搶鎖 429 實測)
# ==============================================================================
Write-Section "2. 分散式鎖驗證 (Watchdog / 固定租約 / 公平鎖 + 併發搶鎖逾時 429)"
$rWatchdog = Invoke-Api -Method "POST" -Path "/lock/execute" -TraceId "trace-lock-wd-$RunTag" -Body @{
    lockKey      = "order-$RunTag"
    holdMillis   = 200
    waitSeconds  = 3
    fairLock     = $false
    leaseSeconds = 0
}
Assert-Condition ($rWatchdog.StatusCode -eq 200 -and $rWatchdog.Body.data.lockMode -eq "WATCHDOG_AUTO_RENEW") "Watchdog 模式成功 (Mode=$($rWatchdog.Body.data.lockMode))"

$rFixed = Invoke-Api -Method "POST" -Path "/lock/execute" -TraceId "trace-lock-fix-$RunTag" -Body @{
    lockKey      = "job-$RunTag"
    holdMillis   = 150
    waitSeconds  = 2
    fairLock     = $false
    leaseSeconds = 5
}
Assert-Condition ($rFixed.StatusCode -eq 200 -and $rFixed.Body.data.lockMode -eq "FIXED_LEASE") "固定租約模式成功 (Mode=$($rFixed.Body.data.lockMode))"

$rFair = Invoke-Api -Method "POST" -Path "/lock/execute" -TraceId "trace-lock-fair-$RunTag" -Body @{
    lockKey      = "coupon-$RunTag"
    holdMillis   = 150
    waitSeconds  = 3
    fairLock     = $true
    leaseSeconds = 0
}
Assert-Condition ($rFair.StatusCode -eq 200 -and $rFair.Body.data.lockMode -eq "FAIR_WATCHDOG") "公平鎖模式成功 (Mode=$($rFair.Body.data.lockMode))"

Write-Host "  -> 啟動併發搶鎖實測（請求 A 持鎖 2500ms；請求 B 等 1 秒預期觸發 429 搶鎖逾時）..." -ForegroundColor Yellow
$contentionKey = "contention-$RunTag"
$jobA = Start-Job -ScriptBlock {
    param($url, $key)
    $body = [System.Text.Encoding]::UTF8.GetBytes((@{
        lockKey = $key; holdMillis = 2500; waitSeconds = 3; fairLock = $false; leaseSeconds = 0
    } | ConvertTo-Json -Compress))
    $req = [System.Net.HttpWebRequest]::Create("$url/lock/execute")
    $req.Method = "POST"
    $req.ContentType = "application/json; charset=utf-8"
    $req.ContentLength = $body.Length
    $s = $req.GetRequestStream(); $s.Write($body, 0, $body.Length); $s.Close()
    try {
        $r = $req.GetResponse()
        $code = [int]$r.StatusCode
        $r.Close()
        return $code
    } catch [System.Net.WebException] {
        return [int]$_.Exception.Response.StatusCode
    }
} -ArgumentList $ApiBase, $contentionKey

Start-Sleep -Milliseconds 350
$respB = Invoke-Api -Method "POST" -Path "/lock/execute" -TraceId "trace-lock-b-$RunTag" -Body @{
    lockKey      = $contentionKey
    holdMillis   = 100
    waitSeconds  = 1
    fairLock     = $false
    leaseSeconds = 0
}
$statusA = Receive-Job -Job $jobA -Wait
Remove-Job -Job $jobA

Assert-Condition ($statusA -eq 200) "併發搶鎖：先到請求 A 應成功取得鎖 (HTTP=$statusA)"
Assert-Condition ($respB.StatusCode -eq 429 -or ($null -ne $respB.Body -and $respB.Body.code -eq 429)) "併發搶鎖：後到請求 B 逾時應回傳 429 (HTTP=$($respB.StatusCode), code=$($respB.Body.code))"

# ==============================================================================
# Step 3: 高併發秒殺扣庫存 (無鎖對照組 vs 有鎖零超賣 + JPA 紀錄表驗證)
# ==============================================================================
Write-Section "3. 高併發秒殺扣庫存壓測 (無鎖對比 vs 有鎖零超賣 + JPA 寫表)"
$noLockResp = Invoke-Api -Method "POST" -Path "/concurrency/flash-sale" -TraceId "trace-fs-nolock-$RunTag" -Body @{
    skuId              = "SKU-NOLOCK-$RunTag"
    initialStock       = 10
    concurrentRequests = 30
    useLock            = $false
    fairLock           = $false
}
Assert-Condition ($noLockResp.StatusCode -eq 200) "無鎖對照組完成：success=$($noLockResp.Body.data.successCount), finalStock=$($noLockResp.Body.data.finalStock), oversold=$($noLockResp.Body.data.oversold)"

$lockedResp = Invoke-Api -Method "POST" -Path "/concurrency/flash-sale" -TraceId "trace-fs-locked-$RunTag" -Body @{
    skuId              = "SKU-LOCKED-$RunTag"
    initialStock       = 10
    concurrentRequests = 30
    useLock            = $true
    fairLock           = $false
}
Assert-Condition ($lockedResp.StatusCode -eq 200) "有鎖秒殺壓測 HTTP 200"
Assert-Condition ($lockedResp.Body.data.oversold -eq $false) "有鎖秒殺壓測必須嚴格零超賣 (oversold=$($lockedResp.Body.data.oversold))"
Assert-Condition ($lockedResp.Body.data.successCount -eq 10 -and $lockedResp.Body.data.finalStock -eq 0) "10 件庫存被 30 併發搶購：成功=10、剩餘=0 (實際: success=$($lockedResp.Body.data.successCount), final=$($lockedResp.Body.data.finalStock), elapsed=$($lockedResp.Body.data.elapsedMillis)ms)"

$fsRecords = Invoke-Api -Method "GET" -Path "/concurrency/flash-sale/records" -TraceId "trace-fs-records-$RunTag"
Assert-Condition ($fsRecords.StatusCode -eq 200 -and $fsRecords.Body.data.Count -ge 2) "JPA 表 redis_flash_sale_record 應記錄至少 2 筆壓測歷史 (實際: $($fsRecords.Body.data.Count) 筆)"

# ==============================================================================
# Step 4: 分散式令牌桶限流 + JPA 測試表 (redis_rate_limit_record) 驗證
# ==============================================================================
Write-Section "4. 分散式令牌桶限流驗證 (批次 + 單次 429 + JPA 落庫核對)"
$clearResp = Invoke-Api -Method "DELETE" -Path "/rate-limit/records" -TraceId "trace-rl-clear-$RunTag"
Assert-Condition ($clearResp.StatusCode -eq 200) "清空 JPA 限流測試表成功"

$batchKey = "sms:batch-$RunTag"
$rlBatch = Invoke-Api -Method "POST" -Path "/rate-limit/check" -TraceId "trace-rl-batch-$RunTag" -Body @{
    resourceKey   = $batchKey
    maxPermits    = 3
    windowSeconds = 10
    attempts      = 5
    throwOnLimit  = $false
}
Assert-Condition ($rlBatch.StatusCode -eq 200) "批次限流檢查 HTTP 200"
Assert-Condition ($rlBatch.Body.data.allowedCount -eq 3 -and $rlBatch.Body.data.rejectedCount -eq 2) "批次連發 5 次 (上限 3/10s)：放行=3、攔截=2 (實際: allowed=$($rlBatch.Body.data.allowedCount), rejected=$($rlBatch.Body.data.rejectedCount))"

$singleKey = "api:single-$RunTag"
$rl1 = Invoke-Api -Method "POST" -Path "/rate-limit/check" -TraceId "trace-rl-s1-$RunTag" -Body @{
    resourceKey = $singleKey; maxPermits = 2; windowSeconds = 15; attempts = 1; throwOnLimit = $true
}
$rl2 = Invoke-Api -Method "POST" -Path "/rate-limit/check" -TraceId "trace-rl-s2-$RunTag" -Body @{
    resourceKey = $singleKey; maxPermits = 2; windowSeconds = 15; attempts = 1; throwOnLimit = $true
}
$rl3 = Invoke-Api -Method "POST" -Path "/rate-limit/check" -TraceId "trace-rl-s3-$RunTag" -Body @{
    resourceKey = $singleKey; maxPermits = 2; windowSeconds = 15; attempts = 1; throwOnLimit = $true
}
Assert-Condition ($rl1.StatusCode -eq 200 -and $rl2.StatusCode -eq 200) "單次限流前 2 次請求應放行 (HTTP=$($rl1.StatusCode), $($rl2.StatusCode))"
Assert-Condition ($rl3.StatusCode -eq 429 -or ($null -ne $rl3.Body -and $rl3.Body.code -eq 429)) "單次限流第 3 次應觸發 429 (HTTP=$($rl3.StatusCode), code=$($rl3.Body.code))"

$rlRecordsAll = Invoke-Api -Method "GET" -Path "/rate-limit/records" -TraceId "trace-rl-list-$RunTag"
$rlRecordsSingle = Invoke-Api -Method "GET" -Path "/rate-limit/records?resourceKey=$singleKey" -TraceId "trace-rl-filter-$RunTag"
Assert-Condition ($rlRecordsAll.StatusCode -eq 200 -and $rlRecordsAll.Body.data.Count -eq 8) "JPA 表 redis_rate_limit_record 應準確落庫 8 筆 (5 批次 + 3 單次，實際: $($rlRecordsAll.Body.data.Count) 筆)"
Assert-Condition ($rlRecordsSingle.StatusCode -eq 200 -and $rlRecordsSingle.Body.data.Count -eq 3) "依 resourceKey=$singleKey 篩選應回傳 3 筆 (2 ALLOWED + 1 REJECTED，實際: $($rlRecordsSingle.Body.data.Count) 筆)"

# ==============================================================================
# Step 5: 冪等防重送與異常釋放重試
# ==============================================================================
Write-Section "5. 冪等防重送與失敗主動釋放驗證 (IdempotencyStore)"
$reqId = "REQ-$RunTag-001"
$idem1 = Invoke-Api -Method "POST" -Path "/idempotency/submit" -TraceId "trace-idem-1-$RunTag" -Body @{
    requestId = $reqId; ttlSeconds = 60; simulateFailure = $false
}
$idem2 = Invoke-Api -Method "POST" -Path "/idempotency/submit" -TraceId "trace-idem-2-$RunTag" -Body @{
    requestId = $reqId; ttlSeconds = 60; simulateFailure = $false
}
Assert-Condition ($idem1.Body.data.accepted -eq $true -and $idem1.Body.data.duplicate -eq $false) "首次提交 $reqId 受理成功"
Assert-Condition ($idem2.Body.data.accepted -eq $false -and $idem2.Body.data.duplicate -eq $true) "重複提交 $reqId 遭冪等攔截"

$retryReqId = "REQ-$RunTag-RETRY"
$idemFail = Invoke-Api -Method "POST" -Path "/idempotency/submit" -TraceId "trace-idem-fail-$RunTag" -Body @{
    requestId = $retryReqId; ttlSeconds = 60; simulateFailure = $true
}
$idemRetry = Invoke-Api -Method "POST" -Path "/idempotency/submit" -TraceId "trace-idem-retry-$RunTag" -Body @{
    requestId = $retryReqId; ttlSeconds = 60; simulateFailure = $false
}
Assert-Condition ($idemFail.Body.data.releasedOnFailure -eq $true) "模擬失敗主動釋放冪等鍵"
Assert-Condition ($idemRetry.Body.data.accepted -eq $true) "釋放後同 RequestId 重試受理成功"

# ==============================================================================
# Step 6: 熱點商品單飛防擊穿純 JSON 快取
# ==============================================================================
Write-Section "6. 熱點商品單飛防擊穿純 JSON 快取驗證 (CacheOperator.getOrLoadWithLock)"
$itemId = "ITEM-$RunTag"
$hot1 = Invoke-Api -Method "GET" -Path "/cache/hot-item/$itemId" -TraceId "trace-hot-1-$RunTag"
$hot2 = Invoke-Api -Method "GET" -Path "/cache/hot-item/$itemId" -TraceId "trace-hot-2-$RunTag"
Assert-Condition ($hot1.StatusCode -eq 200 -and $hot1.Body.data.loadedFromDb -eq $true) "首次查詢 $itemId 走單飛回源載入 (loadedFromDb=$($hot1.Body.data.loadedFromDb))"
Assert-Condition ($hot2.StatusCode -eq 200 -and $hot2.Body.data.loadedFromDb -eq $false) "二次查詢 $itemId 直接命中純 JSON 快取 (loadedFromDb=$($hot2.Body.data.loadedFromDb))"

# ==============================================================================
# 總結報告
# ==============================================================================
Write-Section "測試總結"
Write-Host "  PASS : $PassCount" -ForegroundColor Green
Write-Host "  FAIL : $FailCount" -ForegroundColor $(if ($FailCount -eq 0) { "Green" } else { "Red" })
Write-Host "  H2 Console: $($BaseUrl.TrimEnd('/'))/h2-console (JDBC: jdbc:h2:mem:testdb, User: sa)" -ForegroundColor Gray

if ($FailCount -gt 0) {
    exit 1
}
exit 0
