<#
.SYNOPSIS
    TC-05 專項輔助腳本：模擬極速併發連點相同 RequestId 驗證冪等防重送與異常釋放重試
.DESCRIPTION
    1. 同時併發送出 ClickCount 次完全相同之 requestId，驗證僅 1 次 accepted=true、其餘皆 duplicate=true
    2. 示範 simulateFailure=true 主動釋放冪等鍵後，再次重送相同 requestId 可重新受理成功
.EXAMPLE
    .\demo-service\scripts\test-redis-idempotency-burst.ps1
    .\demo-service\scripts\test-redis-idempotency-burst.ps1 -ClickCount 8 -TtlSeconds 60
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$RequestId = ("REQ-BURST-" + (Get-Date -Format "HHmmss")),
    [int]$ClickCount = 5,
    [long]$TtlSeconds = 60
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$Endpoint = "$($BaseUrl.TrimEnd('/'))/api/v1/redis-sample/idempotency/submit"

Write-Host "==============================================================================" -ForegroundColor Cyan
Write-Host " TC-05 冪等防重送併發連點實測 (RequestId=$RequestId, 併發連點=$ClickCount 次)" -ForegroundColor Cyan
Write-Host "==============================================================================" -ForegroundColor Cyan

$workerBlock = {
    param($url, $reqId, $ttl, $idx)
    $bodyBytes = [System.Text.Encoding]::UTF8.GetBytes((@{
        requestId       = $reqId
        ttlSeconds      = $ttl
        simulateFailure = $false
    } | ConvertTo-Json -Compress))
    $req = [System.Net.HttpWebRequest]::Create($url)
    $req.Method = "POST"
    $req.ContentType = "application/json; charset=utf-8"
    $req.Accept = "application/json"
    $req.Headers.Add("X-Trace-Id", "trace-idem-burst-$idx")
    $req.Timeout = 30000
    $req.ContentLength = $bodyBytes.Length
    $reqStream = $req.GetRequestStream()
    $reqStream.Write($bodyBytes, 0, $bodyBytes.Length)
    $reqStream.Close()
    $resp = $req.GetResponse()
    $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
    $raw = $reader.ReadToEnd()
    $reader.Close()
    $resp.Close()
    $data = ($raw | ConvertFrom-Json).data
    return [pscustomobject]@{
        ClickNo   = $idx
        RequestId = $data.requestId
        Accepted  = $data.accepted
        Duplicate = $data.duplicate
        Message   = $data.message
    }
}

$jobs = @()
for ($i = 1; $i -le $ClickCount; $i++) {
    $jobs += Start-Job -ScriptBlock $workerBlock -ArgumentList $Endpoint, $RequestId, $TtlSeconds, $i
}

$results = $jobs | Wait-Job | Receive-Job | Sort-Object ClickNo
$jobs | Remove-Job

$results | Format-Table ClickNo, RequestId, Accepted, Duplicate, Message -AutoSize

$acceptedCount = @($results | Where-Object { $_.Accepted -eq $true }).Count
$dupCount = @($results | Where-Object { $_.Duplicate -eq $true }).Count
Write-Host "併發連點統計：首次受理 (accepted=true) = $acceptedCount 筆 ｜ 冪等攔截 (duplicate=true) = $dupCount 筆" `
    -ForegroundColor $(if ($acceptedCount -eq 1 -and $dupCount -eq ($ClickCount - 1)) { "Green" } else { "Red" })

# 第二階段：示範模擬失敗釋放鍵後允許重試
Write-Host ""
Write-Host "-> 驗證「模擬失敗主動釋放冪等鍵 -> 再次重試成功」流程：" -ForegroundColor Yellow
$retryId = "$RequestId-RETRY"

function Invoke-IdemPost([hashtable]$Body) {
    $bytes = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Compress))
    $req = [System.Net.HttpWebRequest]::Create($Endpoint)
    $req.Method = "POST"
    $req.ContentType = "application/json; charset=utf-8"
    $req.Accept = "application/json"
    $req.Timeout = 30000
    $req.ContentLength = $bytes.Length
    $reqStream = $req.GetRequestStream()
    $reqStream.Write($bytes, 0, $bytes.Length)
    $reqStream.Close()
    $resp = $req.GetResponse()
    $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
    $raw = $reader.ReadToEnd()
    $reader.Close()
    $resp.Close()
    return ($raw | ConvertFrom-Json)
}

$failResp = Invoke-IdemPost @{ requestId = $retryId; ttlSeconds = $TtlSeconds; simulateFailure = $true }
Write-Host "  1) simulateFailure=true  -> accepted=$($failResp.data.accepted), releasedOnFailure=$($failResp.data.releasedOnFailure)" -ForegroundColor Yellow

$retryResp = Invoke-IdemPost @{ requestId = $retryId; ttlSeconds = $TtlSeconds; simulateFailure = $false }
Write-Host "  2) 重送相同 RequestId    -> accepted=$($retryResp.data.accepted), duplicate=$($retryResp.data.duplicate)" -ForegroundColor $(if ($retryResp.data.accepted) { "Green" } else { "Red" })
