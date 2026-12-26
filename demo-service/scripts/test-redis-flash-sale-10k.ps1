<#
.SYNOPSIS
    TC-03 專項壓測腳本：電商秒殺「10,000 搶 10」真實寫入 DB 訂單表 (redis_flash_sale_order) 實測
.DESCRIPTION
    自動對比兩組實戰壓測並查驗 H2/JPA 訂單表實際寫入筆數：
      1. 無鎖對照組 (useLock=false, 200 搶 10)：直觀呈現 DB 寫出超過 10 筆超賣髒單
      2. 有鎖壓測組 (useLock=true, 10,000 搶 10)：驗證 DB 訂單表嚴格僅寫入 10 筆、剩餘庫存 0、0 超賣
      3. 呼叫 GET /concurrency/flash-sale/orders?skuId=... 印出完整 10 筆得標買家訂單明細
.EXAMPLE
    .\demo-service\scripts\test-redis-flash-sale-10k.ps1
    .\demo-service\scripts\test-redis-flash-sale-10k.ps1 -Concurrency 10000 -InitialStock 10
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [int]$InitialStock = 10,
    [int]$Concurrency = 10000,
    [int]$NoLockConcurrency = 200,
    [switch]$FairLock
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$ApiBase = "$($BaseUrl.TrimEnd('/'))/api/v1/redis-sample"
$RunTag = Get-Date -Format "HHmmss"

function Invoke-JsonRequest([string]$Method, [string]$Url, [hashtable]$Body = $null, [string]$TraceId = "") {
    $req = [System.Net.HttpWebRequest]::Create($Url)
    $req.Method = $Method
    $req.Accept = "application/json"
    $req.Timeout = 60000
    if (-not [string]::IsNullOrWhiteSpace($TraceId)) {
        $req.Headers.Add("X-Trace-Id", $TraceId)
    }
    if ($null -ne $Body) {
        $bytes = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Compress))
        $req.ContentType = "application/json; charset=utf-8"
        $req.ContentLength = $bytes.Length
        $reqStream = $req.GetRequestStream()
        $reqStream.Write($bytes, 0, $bytes.Length)
        $reqStream.Close()
    }
    $resp = $req.GetResponse()
    $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
    $raw = $reader.ReadToEnd()
    $reader.Close()
    $resp.Close()
    return ($raw | ConvertFrom-Json).data
}

function Invoke-PostJson([string]$Url, [hashtable]$Body, [string]$TraceId) {
    return Invoke-JsonRequest -Method "POST" -Url $Url -Body $Body -TraceId $TraceId
}

Write-Host "==============================================================================" -ForegroundColor Cyan
Write-Host " TC-03 電商高併發搶購真實寫 DB 訂單壓測 (目標: $Concurrency 搶 $InitialStock)" -ForegroundColor Cyan
Write-Host "==============================================================================" -ForegroundColor Cyan

# 1. 無鎖對照組
$noLockSku = "SKU-NOLOCK-$RunTag"
Write-Host ""
Write-Host "[1/3] 執行無鎖對照組 (SKU=$noLockSku, $NoLockConcurrency 人搶 $InitialStock 件, useLock=false)..." -ForegroundColor Yellow
$noLockData = Invoke-PostJson "$ApiBase/concurrency/flash-sale" @{
    skuId              = $noLockSku
    initialStock       = $InitialStock
    concurrentRequests = $NoLockConcurrency
    useLock            = $false
    fairLock           = $false
} "trace-10k-nolock-$RunTag"

Write-Host "  結果：成功扣減=$($noLockData.successCount) ｜ DB 訂單表實際寫入=$($noLockData.persistedOrderCount) 筆 ｜ 剩餘庫存=$($noLockData.finalStock) ｜ 是否超賣=$($noLockData.oversold) ｜ 耗時=$($noLockData.elapsedMillis)ms" `
    -ForegroundColor $(if ($noLockData.oversold) { "Red" } else { "Yellow" })

# 2. 有鎖 10,000 搶 10 主壓測
$lockedSku = "SKU-10K-LOCKED-$RunTag"
Write-Host ""
Write-Host "[2/3] 執行 Redis 分散式鎖壓測 (SKU=$lockedSku, $Concurrency 人搶 $InitialStock 件, useLock=true)..." -ForegroundColor Yellow
$lockedData = Invoke-PostJson "$ApiBase/concurrency/flash-sale" @{
    skuId              = $lockedSku
    initialStock       = $InitialStock
    concurrentRequests = $Concurrency
    useLock            = $true
    fairLock           = $FairLock.IsPresent
} "trace-10k-locked-$RunTag"

$passed = ($lockedData.oversold -eq $false) -and ($lockedData.persistedOrderCount -eq $InitialStock) -and ($lockedData.finalStock -eq 0)
Write-Host "  結果：鎖模式=$($lockedData.lockMode) ｜ 成功扣減=$($lockedData.successCount) ｜ DB 訂單表實際寫入=$($lockedData.persistedOrderCount) 筆 ｜ 售罄攔截=$($lockedData.outOfStockCount) ｜ 剩餘庫存=$($lockedData.finalStock) ｜ 耗時=$($lockedData.elapsedMillis)ms" `
    -ForegroundColor $(if ($passed) { "Green" } else { "Red" })
Write-Host "  結論：$($lockedData.summary)" -ForegroundColor $(if ($passed) { "Green" } else { "Red" })

# 3. 查詢 JPA 訂單表 (redis_flash_sale_order) 親眼驗證那 10 筆訂單
Write-Host ""
Write-Host "[3/3] 查詢 JPA 訂單表 (GET /concurrency/flash-sale/orders?skuId=$lockedSku)：" -ForegroundColor Cyan
$orders = Invoke-JsonRequest -Method "GET" -Url "$ApiBase/concurrency/flash-sale/orders?skuId=$lockedSku"
$orders | Select-Object orderId, skuId, buyerId, lockMode, stockAfterDeduct, traceId, createdOrderAt | Format-Table -AutoSize

Write-Host "驗證總結：DB 訂單表實際查詢筆數 = $($orders.Count) 筆 (預期嚴格等於 $InitialStock 筆)" `
    -ForegroundColor $(if ($orders.Count -eq $InitialStock -and $passed) { "Green" } else { "Red" })
Write-Host "H2 Console SQL：SELECT * FROM redis_flash_sale_order WHERE sku_id = '$lockedSku' ORDER BY created_order_at ASC;" -ForegroundColor Gray

if (-not $passed -or $orders.Count -ne $InitialStock) {
    exit 1
}
exit 0
