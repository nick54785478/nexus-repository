<#
.SYNOPSIS
    TC-02 (情境 02-D) 專項輔助腳本：分散式鎖多併發搶鎖逾時 429 實測
.DESCRIPTION
    自動同時發起多個請求爭搶同一把 Redis 分散式鎖：
      - 第 1 支請求持鎖 HoldMillis 毫秒 (預設 2500ms)
      - 後續請求於 300ms 後同時衝入搶鎖，等待 WaitSeconds 秒 (預設 1s)
    實測驗證僅第 1 支成功 (HTTP 200)，其餘併發請求皆觸發 429 LockAcquisitionException。
.EXAMPLE
    .\demo-service\scripts\test-redis-lock-contention.ps1
    .\demo-service\scripts\test-redis-lock-contention.ps1 -LockKey "busy-01" -HoldMillis 3000 -WaitSeconds 1 -Contenders 3
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$LockKey = ("busy-" + (Get-Date -Format "HHmmss")),
    [int]$HoldMillis = 2500,
    [int]$WaitSeconds = 1,
    [int]$Contenders = 2,
    [switch]$FairLock
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$Endpoint = "$($BaseUrl.TrimEnd('/'))/api/v1/redis-sample/lock/execute"

Write-Host "==============================================================================" -ForegroundColor Cyan
Write-Host " TC-02-D 分散式鎖併發搶鎖實測 (LockKey=$LockKey, Hold=${HoldMillis}ms, Wait=${WaitSeconds}s)" -ForegroundColor Cyan
Write-Host "==============================================================================" -ForegroundColor Cyan

$workerBlock = {
    param($url, $key, $hold, $wait, $fair, $traceId, $label)
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $bodyJson = @{
        lockKey      = $key
        holdMillis   = $hold
        waitSeconds  = $wait
        fairLock     = [bool]$fair
        leaseSeconds = 0
    } | ConvertTo-Json -Compress
    $bodyBytes = [System.Text.Encoding]::UTF8.GetBytes($bodyJson)

    $req = [System.Net.HttpWebRequest]::Create($url)
    $req.Method = "POST"
    $req.ContentType = "application/json; charset=utf-8"
    $req.Accept = "application/json"
    $req.Headers.Add("X-Trace-Id", $traceId)
    $req.Timeout = 30000
    $req.ContentLength = $bodyBytes.Length
    $reqStream = $req.GetRequestStream()
    $reqStream.Write($bodyBytes, 0, $bodyBytes.Length)
    $reqStream.Close()

    try {
        $resp = $req.GetResponse()
        $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        $raw = $reader.ReadToEnd()
        $reader.Close()
        $httpStatus = [int]$resp.StatusCode
        $resp.Close()
        $sw.Stop()
        $parsed = $raw | ConvertFrom-Json
        return [pscustomobject]@{
            Label      = $label
            TraceId    = $traceId
            HttpStatus = $httpStatus
            Code       = $parsed.code
            LockMode   = $parsed.data.lockMode
            ElapsedMs  = $sw.ElapsedMilliseconds
            Message    = $parsed.data.message
        }
    } catch [System.Net.WebException] {
        $sw.Stop()
        $webResp = $_.Exception.Response
        if ($null -eq $webResp) {
            return [pscustomobject]@{
                Label = $label; TraceId = $traceId; HttpStatus = 0; Code = -1
                LockMode = "-"; ElapsedMs = $sw.ElapsedMilliseconds; Message = $_.Exception.Message
            }
        }
        $httpStatus = [int]$webResp.StatusCode
        $reader = New-Object System.IO.StreamReader($webResp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        $raw = $reader.ReadToEnd()
        $reader.Close()
        $webResp.Close()
        $parsed = $null
        try { $parsed = $raw | ConvertFrom-Json } catch { }
        return [pscustomobject]@{
            Label      = $label
            TraceId    = $traceId
            HttpStatus = $httpStatus
            Code       = if ($parsed) { $parsed.code } else { $httpStatus }
            LockMode   = "-"
            ElapsedMs  = $sw.ElapsedMilliseconds
            Message    = if ($parsed) { $parsed.message } else { $raw }
        }
    }
}

$jobs = @()
# 1. 先送出持有者請求 A
$jobs += Start-Job -ScriptBlock $workerBlock -ArgumentList $Endpoint, $LockKey, $HoldMillis, ($WaitSeconds + 3), $FairLock.IsPresent, "trace-lock-holder", "請求-A(持鎖)"
Start-Sleep -Milliseconds 300

# 2. 同時送出多筆競爭請求
for ($i = 1; $i -le $Contenders; $i++) {
    $jobs += Start-Job -ScriptBlock $workerBlock -ArgumentList $Endpoint, $LockKey, 100, $WaitSeconds, $FairLock.IsPresent, "trace-lock-contender-$i", "請求-B$i(搶鎖)"
}

$results = $jobs | Wait-Job | Receive-Job
$jobs | Remove-Job

$results | Format-Table Label, HttpStatus, Code, LockMode, ElapsedMs, Message -AutoSize

$okCount = @($results | Where-Object { $_.HttpStatus -eq 200 }).Count
$rejectedCount = @($results | Where-Object { $_.HttpStatus -eq 429 -or $_.Code -eq 429 }).Count
Write-Host "統計結果：成功取得鎖 = $okCount 筆 ｜ 搶鎖逾時(429) = $rejectedCount 筆" -ForegroundColor $(if ($okCount -eq 1 -and $rejectedCount -eq $Contenders) { "Green" } else { "Yellow" })
