<#
.SYNOPSIS
    TC-06 專項輔助腳本：熱點商品冷啟動高併發連點 — 驗證單飛防擊穿 (Single-Flight)
.DESCRIPTION
    針對一個全新未快取之商品編號，同時併發發送 Concurrency 筆 GET 查詢，
    驗證底層 CacheOperator.getOrLoadWithLock 僅放行 1 筆回源 (loadedFromDb=true)，
    其餘併發請求皆在 Double-Check 階段直接命中純 JSON 快取 (loadedFromDb=false)，且 loadedAt 完全一致。
.EXAMPLE
    .\demo-service\scripts\test-redis-hot-cache-singleflight.ps1
    .\demo-service\scripts\test-redis-hot-cache-singleflight.ps1 -ItemId "ITEM-HOT-999" -Concurrency 8
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$ItemId = ("ITEM-SF-" + (Get-Date -Format "HHmmss")),
    [int]$Concurrency = 6
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$Endpoint = "$($BaseUrl.TrimEnd('/'))/api/v1/redis-sample/cache/hot-item/$ItemId"

Write-Host "==============================================================================" -ForegroundColor Cyan
Write-Host " TC-06 熱點商品冷啟動單飛防擊穿實測 (ItemId=$ItemId, 同時併發=$Concurrency 筆)" -ForegroundColor Cyan
Write-Host "==============================================================================" -ForegroundColor Cyan

$workerBlock = {
    param($url, $idx)
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $resp = Invoke-WebRequest -Uri $url -Method GET -Headers @{ "X-Trace-Id" = "trace-hot-sf-$idx" } -UseBasicParsing
    $sw.Stop()
    $data = ($resp.Content | ConvertFrom-Json).data
    return [pscustomobject]@{
        ReqNo        = $idx
        ItemId       = $data.itemId
        LoadedFromDb = $data.loadedFromDb
        LoadedAt     = $data.loadedAt
        ElapsedMs    = $sw.ElapsedMilliseconds
    }
}

$jobs = @()
for ($i = 1; $i -le $Concurrency; $i++) {
    $jobs += Start-Job -ScriptBlock $workerBlock -ArgumentList $Endpoint, $i
}

$results = $jobs | Wait-Job | Receive-Job | Sort-Object ReqNo
$jobs | Remove-Job

$results | Format-Table ReqNo, ItemId, LoadedFromDb, LoadedAt, ElapsedMs -AutoSize

$dbLoads = ($results | Where-Object { $_.LoadedFromDb -eq $true }).Count
$cacheHits = ($results | Where-Object { $_.LoadedFromDb -eq $false }).Count
$distinctTimestamps = ($results | Select-Object -ExpandProperty LoadedAt -Unique).Count

Write-Host "單飛統計：實際回源 DB (loadedFromDb=true) = $dbLoads 次 ｜ 快取命中 (loadedFromDb=false) = $cacheHits 次 ｜ loadedAt 唯一值數 = $distinctTimestamps" `
    -ForegroundColor $(if ($dbLoads -eq 1 -and $distinctTimestamps -eq 1) { "Green" } else { "Yellow" })
