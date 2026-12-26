<#
.SYNOPSIS
    TC-04 (步驟 3) 專項輔助腳本：模擬極速連點觸發限流 429 並查驗 JPA 紀錄表
.DESCRIPTION
    自動執行完整連點限流實驗：
      1. 清空 JPA 表 redis_rate_limit_record (可加 -KeepExisting 保留舊資料)
      2. 以極短間隔連點 ClickCount 次 (預設 6 次，15 秒視窗上限 2 次)
      3. 逐筆即時顯示每一次連點回傳 HTTP 200 或 429 與 TraceId
      4. 呼叫 GET /rate-limit/records?resourceKey=... 印出資料庫完整落庫明細
.EXAMPLE
    .\demo-service\scripts\test-redis-rate-limit-burst.ps1
    .\demo-service\scripts\test-redis-rate-limit-burst.ps1 -ResourceKey "api:checkout" -MaxPermits 2 -WindowSeconds 15 -ClickCount 6
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$ResourceKey = ("api:checkout-" + (Get-Date -Format "HHmmss")),
    [long]$MaxPermits = 2,
    [long]$WindowSeconds = 15,
    [int]$ClickCount = 6,
    [int]$IntervalMillis = 100,
    [switch]$KeepExisting
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$ApiBase = "$($BaseUrl.TrimEnd('/'))/api/v1/redis-sample"

Write-Host "==============================================================================" -ForegroundColor Cyan
Write-Host " TC-04 限流連點實測 (Key=$ResourceKey, 上限=$MaxPermits 次/${WindowSeconds}秒, 連點=$ClickCount 次)" -ForegroundColor Cyan
Write-Host "==============================================================================" -ForegroundColor Cyan

if (-not $KeepExisting) {
    Invoke-WebRequest -Uri "$ApiBase/rate-limit/records" -Method DELETE -UseBasicParsing | Out-Null
    Write-Host "[Prep] 已清空 JPA 表 redis_rate_limit_record" -ForegroundColor Gray
}

$allowed = 0
$rejected = 0

for ($i = 1; $i -le $ClickCount; $i++) {
    $traceId = "trace-burst-$i-$(Get-Date -Format 'HHmmssfff')"
    $bodyBytes = [System.Text.Encoding]::UTF8.GetBytes((@{
        resourceKey   = $ResourceKey
        maxPermits    = $MaxPermits
        windowSeconds = $WindowSeconds
        attempts      = 1
        throwOnLimit  = $true
    } | ConvertTo-Json -Compress))

    try {
        $resp = Invoke-WebRequest -Uri "$ApiBase/rate-limit/check" -Method POST `
            -Headers @{ "X-Trace-Id" = $traceId } `
            -ContentType "application/json; charset=utf-8" -Body $bodyBytes -UseBasicParsing
        $allowed++
        Write-Host ("  第 {0,2} 次連點 -> [HTTP {1}] ALLOWED  | TraceId={2}" -f $i, [int]$resp.StatusCode, $traceId) -ForegroundColor Green
    } catch [System.Net.WebException] {
        $webResp = $_.Exception.Response
        if ($null -eq $webResp) {
            throw "連線失敗，請確認 demo-service 已啟動且 Redis 運作中: $($_.Exception.Message)"
        }
        $code = [int]$webResp.StatusCode
        $reader = New-Object System.IO.StreamReader($webResp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        $raw = $reader.ReadToEnd()
        $reader.Close()
        $parsed = $null
        try { $parsed = $raw | ConvertFrom-Json } catch { }
        $rejected++
        $bizCode = if ($parsed) { $parsed.code } else { $code }
        Write-Host ("  第 {0,2} 次連點 -> [HTTP {1} / Code {2}] REJECTED | TraceId={3}" -f $i, $code, $bizCode, $traceId) -ForegroundColor Red
    }

    if ($i -lt $ClickCount -and $IntervalMillis -gt 0) {
        Start-Sleep -Milliseconds $IntervalMillis
    }
}

Write-Host ""
Write-Host "連點統計：放行 (ALLOWED) = $allowed 次 ｜ 限流攔截 (429 REJECTED) = $rejected 次" -ForegroundColor Cyan

Write-Host ""
Write-Host "-> 查詢 JPA 資料庫落庫明細 (GET /rate-limit/records?resourceKey=$ResourceKey):" -ForegroundColor Yellow
$recordsResp = Invoke-WebRequest -Uri "$ApiBase/rate-limit/records?resourceKey=$([System.Uri]::EscapeDataString($ResourceKey))" -Method GET -UseBasicParsing
$records = ($recordsResp.Content | ConvertFrom-Json).data
$records | Select-Object id, resourceKey, attemptNo, status, traceId, remark, recordedAt | Format-Table -AutoSize
