<#
.SYNOPSIS
    TC-06 專項輔助腳本：熱點商品冷啟動高併發連點 — 驗證單飛防擊穿 (Single-Flight)
.DESCRIPTION
    採用 .NET 輕量執行緒池 (RunspacePool) 搭配 CountdownEvent + ManualResetEventSlim 同時齊發閘門，
    並調高 ServicePointManager.DefaultConnectionLimit，讓所有併發請求於同一毫秒湧入目標冷啟動商品 API，
    實測驗證底層 CacheOperator.getOrLoadWithLock 僅放行 1 筆回源 (loadedFromDb=true)，
    其餘併發請求皆在 Double-Check 階段直接命中純 JSON 快取 (loadedFromDb=false)，且 loadedAt 完全一致。
.EXAMPLE
    .\demo-service\scripts\test-redis-hot-cache-singleflight.ps1
    .\demo-service\scripts\test-redis-hot-cache-singleflight.ps1 -Concurrency 100
    .\demo-service\scripts\test-redis-hot-cache-singleflight.ps1 -ItemId "ITEM-HOT-999" -Concurrency 50 -ShowAll
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$ItemId = ("ITEM-SF-" + (Get-Date -Format "HHmmss")),
    [int]$Concurrency = 50,
    [switch]$ShowAll
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

# 解除 .NET Framework / PowerShell 5.1 預設單主機 2 連線上限，確保所有併發請求真正同時打進伺服器
[System.Net.ServicePointManager]::DefaultConnectionLimit = [Math]::Max($Concurrency + 20, 200)

$Endpoint = "$($BaseUrl.TrimEnd('/'))/api/v1/redis-sample/cache/hot-item/$ItemId"

Write-Host "==============================================================================" -ForegroundColor Cyan
Write-Host " TC-06 熱點商品冷啟動高併發單飛防擊穿實測 (ItemId=$ItemId, 同時齊發=$Concurrency 筆)" -ForegroundColor Cyan
Write-Host "==============================================================================" -ForegroundColor Cyan

$readyLatch = New-Object System.Threading.CountdownEvent($Concurrency)
$startGate = New-Object System.Threading.ManualResetEventSlim($false)

$pool = [System.Management.Automation.Runspaces.RunspaceFactory]::CreateRunspacePool(1, $Concurrency)
$pool.Open()

$workerScript = {
    param($url, $idx, $ready, $gate)
    $ready.Signal() | Out-Null
    $gate.Wait()

    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    try {
        $req = [System.Net.HttpWebRequest]::Create($url)
        $req.Method = "GET"
        $req.Timeout = 30000
        $req.Headers.Add("X-Trace-Id", "trace-hot-sf-$idx")
        $resp = $req.GetResponse()
        $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        $body = $reader.ReadToEnd()
        $reader.Close()
        $statusCode = [int]$resp.StatusCode
        $resp.Close()
        $sw.Stop()

        $data = ($body | ConvertFrom-Json).data
        return [pscustomobject]@{
            ReqNo        = $idx
            HttpStatus   = $statusCode
            ItemId       = $data.itemId
            LoadedFromDb = [bool]$data.loadedFromDb
            LoadedAt     = $data.loadedAt
            ElapsedMs    = $sw.ElapsedMilliseconds
            Error        = ""
        }
    } catch [System.Net.WebException] {
        $sw.Stop()
        $statusCode = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 }
        return [pscustomobject]@{
            ReqNo        = $idx
            HttpStatus   = $statusCode
            ItemId       = "-"
            LoadedFromDb = $false
            LoadedAt     = 0
            ElapsedMs    = $sw.ElapsedMilliseconds
            Error        = $_.Exception.Message
        }
    }
}

$handles = New-Object System.Collections.Generic.List[object]
for ($i = 1; $i -le $Concurrency; $i++) {
    $ps = [System.Management.Automation.PowerShell]::Create()
    $ps.RunspacePool = $pool
    [void]$ps.AddScript($workerScript).AddArgument($Endpoint).AddArgument($i).AddArgument($readyLatch).AddArgument($startGate)
    $handles.Add([pscustomobject]@{
        PowerShell = $ps
        Async      = $ps.BeginInvoke()
    })
}

# 等待所有執行緒就位後一次放行，製造真實熱點快取擊穿瞬間流量
$readyLatch.Wait()
$totalSw = [System.Diagnostics.Stopwatch]::StartNew()
$startGate.Set()

$results = New-Object System.Collections.Generic.List[object]
foreach ($h in $handles) {
    foreach ($item in $h.PowerShell.EndInvoke($h.Async)) {
        $results.Add($item)
    }
    $h.PowerShell.Dispose()
}
$totalSw.Stop()
$pool.Close()
$pool.Dispose()
$readyLatch.Dispose()
$startGate.Dispose()

$sorted = $results | Sort-Object ReqNo
if ($ShowAll -or $Concurrency -le 20) {
    $sorted | Format-Table ReqNo, HttpStatus, ItemId, LoadedFromDb, LoadedAt, ElapsedMs, Error -AutoSize
} else {
    Write-Host "  (顯示實際回源筆數 + 前 10 筆樣本；如欲展開全部 $Concurrency 筆請加 -ShowAll)" -ForegroundColor Gray
    $dbRows = @($sorted | Where-Object { $_.LoadedFromDb -eq $true })
    $sampleRows = @($sorted | Select-Object -First 10)
    (@($dbRows + $sampleRows) | Sort-Object ReqNo -Unique) | Format-Table ReqNo, HttpStatus, ItemId, LoadedFromDb, LoadedAt, ElapsedMs, Error -AutoSize
}

$okCount = @($sorted | Where-Object { $_.HttpStatus -eq 200 }).Count
$failCount = $Concurrency - $okCount
$dbLoads = @($sorted | Where-Object { $_.LoadedFromDb -eq $true }).Count
$cacheHits = @($sorted | Where-Object { $_.HttpStatus -eq 200 -and $_.LoadedFromDb -eq $false }).Count
$distinctTimestamps = @($sorted | Where-Object { $_.HttpStatus -eq 200 } | Select-Object -ExpandProperty LoadedAt -Unique).Count
$avgMs = [Math]::Round((($sorted | Measure-Object -Property ElapsedMs -Average).Average), 1)
$maxMs = ($sorted | Measure-Object -Property ElapsedMs -Maximum).Maximum

Write-Host "==============================================================================" -ForegroundColor Cyan
Write-Host " 壓測總結 (同時齊發 $Concurrency 筆，總耗時 $($totalSw.ElapsedMilliseconds) ms，平均 ${avgMs}ms / 最慢 ${maxMs}ms)" -ForegroundColor Cyan
Write-Host "   HTTP 200 成功 : $okCount 筆 ｜ 失敗/逾時 : $failCount 筆" -ForegroundColor $(if ($failCount -eq 0) { "Green" } else { "Red" })
Write-Host "   實際回源 DB   : $dbLoads 次 (預期 = 1 次)" -ForegroundColor $(if ($dbLoads -eq 1) { "Green" } else { "Red" })
Write-Host "   命中純JSON快取: $cacheHits 次 (預期 = $($okCount - 1) 次)" -ForegroundColor $(if ($cacheHits -eq ($okCount - 1)) { "Green" } else { "Yellow" })
Write-Host "   loadedAt 唯一數: $distinctTimestamps (預期 = 1，證明所有請求共享同一份單飛回填資料)" -ForegroundColor $(if ($distinctTimestamps -eq 1) { "Green" } else { "Red" })
Write-Host "==============================================================================" -ForegroundColor Cyan
