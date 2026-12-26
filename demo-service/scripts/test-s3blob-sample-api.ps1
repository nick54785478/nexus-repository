<#
.SYNOPSIS
    S3Blob Sample API 端到端自動化驗證腳本 (TC-01 ~ TC-08，相容 AWS S3 / MinIO / RustFS 等所有 S3 中間件)
.DESCRIPTION
    針對 demo-service (com.infra.s3blob, Profile: s3blob) 所有 11 支 REST API 執行完整實機驗收：
      1. 查詢 S3Blob SDK 裝配與配置狀態 (GET /status)
      2. 上傳純文字檔 -> HEAD 中繼查詢 -> 串流下載內容比對
      3. Multipart 表單上傳（附加 -TestLargeMultipart 可自動產生 12MB 測試檔驗證 >10MB 自動分片上傳）
      4. 依前綴列舉物件清單 (GET /objects)
      5. 伺服器端複製物件 (POST /objects/copy)
      6. 簽發直傳 PUT 預簽名 URL -> 腳本模擬前端直接 HTTP PUT 寫入 S3 -> 後端 HEAD 核驗
      7. 簽發帶中文另存檔名下載預簽名 URL -> 腳本直接 HTTP GET 下載並核對 Content-Disposition
      8. 單筆刪除 -> 驗證重查回傳 HTTP 404 -> 批次刪除清理所有測試檔 -> 路徑穿越 (../) 攔截 HTTP 400 驗證
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-s3blob-sample-api.ps1
    powershell -ExecutionPolicy Bypass -File .\demo-service\scripts\test-s3blob-sample-api.ps1 -TestLargeMultipart
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [switch]$TestLargeMultipart
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$ApiBase = "$($BaseUrl.TrimEnd('/'))/api/v1/s3blob-sample"
$RunTag = Get-Date -Format "HHmmss"
$PassCount = 0
$FailCount = 0
$CreatedKeys = New-Object System.Collections.Generic.List[string]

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
        [string]$TraceId = "trace-s3-$RunTag"
    )

    $url = "$ApiBase$Path"
    $req = [System.Net.HttpWebRequest]::Create($url)
    $req.Method = $Method
    $req.Accept = "application/json"
    $req.Timeout = 60000
    if (-not [string]::IsNullOrWhiteSpace($TraceId)) {
        $req.Headers.Add("X-Trace-Id", $TraceId)
    }
    if ($null -ne $Body) {
        $json = $Body | ConvertTo-Json -Depth 10 -Compress
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($json)
        $req.ContentType = "application/json; charset=utf-8"
        $req.ContentLength = $bytes.Length
        $s = $req.GetRequestStream(); $s.Write($bytes, 0, $bytes.Length); $s.Close()
    }
    try {
        $resp = $req.GetResponse()
        $statusCode = [int]$resp.StatusCode
        $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        $raw = $reader.ReadToEnd()
        $reader.Close()
        $resp.Close()
        $parsed = $null
        try { $parsed = $raw | ConvertFrom-Json } catch { }
        return [pscustomobject]@{ StatusCode = $statusCode; Body = $parsed; Raw = $raw }
    } catch [System.Net.WebException] {
        $webResp = $_.Exception.Response
        if ($null -eq $webResp) {
            throw "無法連線至 $url，請確認 demo-service (-Dspring.profiles.active=s3blob) 與本機 S3 (MinIO/RustFS) 已啟動: $($_.Exception.Message)"
        }
        $statusCode = [int]$webResp.StatusCode
        $reader = New-Object System.IO.StreamReader($webResp.GetResponseStream(), [System.Text.Encoding]::UTF8)
        $raw = $reader.ReadToEnd()
        $reader.Close()
        $webResp.Close()
        $parsed = $null
        try { $parsed = $raw | ConvertFrom-Json } catch { }
        return [pscustomobject]@{ StatusCode = $statusCode; Body = $parsed; Raw = $raw }
    }
}

function Invoke-MultipartUpload([string]$Directory, [string]$FileName, [string]$ContentType, [byte[]]$FileBytes, [string]$TraceId) {
    $boundary = "----S3BlobBoundary$([Guid]::NewGuid().ToString('N'))"
    $ms = New-Object System.IO.MemoryStream
    $enc = [System.Text.Encoding]::UTF8

    $part1 = "--$boundary`r`nContent-Disposition: form-data; name=`"directory`"`r`n`r`n$Directory`r`n"
    $b1 = $enc.GetBytes($part1); $ms.Write($b1, 0, $b1.Length)

    $part2Header = "--$boundary`r`nContent-Disposition: form-data; name=`"file`"; filename=`"$FileName`"`r`nContent-Type: $ContentType`r`n`r`n"
    $b2 = $enc.GetBytes($part2Header); $ms.Write($b2, 0, $b2.Length)
    $ms.Write($FileBytes, 0, $FileBytes.Length)

    $footer = "`r`n--$boundary--`r`n"
    $b3 = $enc.GetBytes($footer); $ms.Write($b3, 0, $b3.Length)
    $payload = $ms.ToArray()
    $ms.Close()

    $req = [System.Net.HttpWebRequest]::Create("$ApiBase/objects/upload")
    $req.Method = "POST"
    $req.ContentType = "multipart/form-data; boundary=$boundary"
    $req.Headers.Add("X-Trace-Id", $TraceId)
    $req.Timeout = 120000
    $req.ContentLength = $payload.Length
    $s = $req.GetRequestStream(); $s.Write($payload, 0, $payload.Length); $s.Close()

    $resp = $req.GetResponse()
    $statusCode = [int]$resp.StatusCode
    $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
    $raw = $reader.ReadToEnd()
    $reader.Close(); $resp.Close()
    return [pscustomobject]@{ StatusCode = $statusCode; Body = ($raw | ConvertFrom-Json); Raw = $raw }
}

# ==============================================================================
# Step 1: 查詢 S3Blob SDK 裝配狀態
# ==============================================================================
Write-Section "1. 查詢 S3Blob SDK 裝配與配置狀態 (GET /status)"
$status = Invoke-Api -Method "GET" -Path "/status" -TraceId "trace-s3-status-$RunTag"
Assert-Condition ($status.StatusCode -eq 200) "HTTP 狀態碼應為 200 (實際: $($status.StatusCode))"
Assert-Condition ($status.Body.data.enabled -eq $true) "blcpgt.s3blob.enabled 應為 true"
Assert-Condition ($status.Body.data.storageAdapter -like "*S3BlobStorageOperatorImpl") "儲存實作應為 S3BlobStorageOperatorImpl"
Write-Host "  Info: bucket=$($status.Body.data.defaultBucket), endpoint=$($status.Body.data.endpoint), pathStyle=$($status.Body.data.pathStyleAccess), checksumWhenRequired=$($status.Body.data.checksumWhenRequired)" -ForegroundColor Gray

# ==============================================================================
# Step 2: 上傳純文字 -> HEAD 中繼查詢 -> 串流下載內容比對
# ==============================================================================
Write-Section "2. 純文字上傳 + HEAD 中繼查詢 + 串流下載比對"
$textPayload = "Hello S3Blob SDK! 中文內容驗證 ($RunTag)"
$upText = Invoke-Api -Method "POST" -Path "/objects/text" -TraceId "trace-s3-text-$RunTag" -Body @{
    directory    = "notes-$RunTag"
    filename     = "greeting.txt"
    content      = $textPayload
    contentType  = "text/plain; charset=utf-8"
    userMetadata = @{ "biz-tag" = "demo-$RunTag" }
}
Assert-Condition ($upText.StatusCode -eq 200 -and -not [string]::IsNullOrWhiteSpace($upText.Body.data.objectKey)) "純文字上傳成功 (Key=$($upText.Body.data.objectKey), ETag=$($upText.Body.data.eTag))"
$textKey = $upText.Body.data.objectKey
$CreatedKeys.Add($textKey)

$encodedTextKey = [System.Uri]::EscapeDataString($textKey)
$metaResp = Invoke-Api -Method "GET" -Path "/objects/metadata?objectKey=$encodedTextKey" -TraceId "trace-s3-head-$RunTag"
Assert-Condition ($metaResp.StatusCode -eq 200 -and $metaResp.Body.data.size -eq ([System.Text.Encoding]::UTF8.GetByteCount($textPayload))) "HEAD 中繼資料大小相符 (Size=$($metaResp.Body.data.size))"

$dlResp = Invoke-Api -Method "GET" -Path "/objects/download?objectKey=$encodedTextKey" -TraceId "trace-s3-dl-$RunTag"
Assert-Condition ($dlResp.StatusCode -eq 200 -and $dlResp.Raw -eq $textPayload) "串流下載內容與原始中文文字完全一致"

# ==============================================================================
# Step 3: Multipart 表單二進位上傳（可選 12MB 大檔分片上傳實測）
# ==============================================================================
Write-Section "3. Multipart 表單檔案上傳驗證 (POST /objects/upload)"
$binSize = if ($TestLargeMultipart) { 12 * 1024 * 1024 } else { 64 * 1024 }
$binBytes = New-Object byte[] $binSize
(New-Object System.Random).NextBytes($binBytes)
$binName = if ($TestLargeMultipart) { "large-12mb.bin" } else { "sample-64kb.bin" }
Write-Host "  -> 上傳檔案: $binName ($binSize bytes)..." -ForegroundColor Yellow
$upBin = Invoke-MultipartUpload -Directory "uploads-$RunTag" -FileName $binName -ContentType "application/octet-stream" -FileBytes $binBytes -TraceId "trace-s3-bin-$RunTag"
Assert-Condition ($upBin.StatusCode -eq 200 -and $upBin.Body.data.size -eq $binSize) "Multipart 上傳成功 (Key=$($upBin.Body.data.objectKey), Size=$($upBin.Body.data.size))"
$CreatedKeys.Add($upBin.Body.data.objectKey)

# ==============================================================================
# Step 4: 依前綴列舉物件清單
# ==============================================================================
Write-Section "4. 依前綴列舉物件清單 (GET /objects)"
$listResp = Invoke-Api -Method "GET" -Path "/objects?prefix=notes-$RunTag&maxKeys=20" -TraceId "trace-s3-list-$RunTag"
Assert-Condition ($listResp.StatusCode -eq 200 -and @($listResp.Body.data).Count -ge 1) "前綴 notes-$RunTag 應至少列舉出 1 筆物件 (實際: $(@($listResp.Body.data).Count) 筆)"

# ==============================================================================
# Step 5: 伺服器端複製物件
# ==============================================================================
Write-Section "5. 伺服器端複製物件 (POST /objects/copy)"
$copyTargetKey = "archive-$RunTag/copied-greeting.txt"
$copyResp = Invoke-Api -Method "POST" -Path "/objects/copy" -TraceId "trace-s3-copy-$RunTag" -Body @{
    sourceKey = $textKey
    targetKey = $copyTargetKey
}
Assert-Condition ($copyResp.StatusCode -eq 200 -and $copyResp.Body.data.objectKey -like "*$copyTargetKey") "伺服器端複製成功 (Target=$($copyResp.Body.data.objectKey))"
$CreatedKeys.Add($copyResp.Body.data.objectKey)

# ==============================================================================
# Step 6: 預簽名直傳 PUT URL（前端免經 Java 後端直接寫入 S3）
# ==============================================================================
Write-Section "6. 預簽名直傳 PUT 實測 (POST /presign/upload -> 直接 PUT S3)"
$presignUp = Invoke-Api -Method "POST" -Path "/presign/upload" -TraceId "trace-s3-pup-$RunTag" -Body @{
    directory        = "direct-$RunTag"
    originalFilename = "direct-upload.txt"
    contentType      = "text/plain"
    expirySeconds    = 300
}
Assert-Condition ($presignUp.StatusCode -eq 200 -and $presignUp.Body.data.httpMethod -eq "PUT") "取得直傳 PUT 預簽名網址成功 (Key=$($presignUp.Body.data.objectKey))"

$directContent = "Direct-to-S3 Presigned PUT content ($RunTag)"
$directBytes = [System.Text.Encoding]::UTF8.GetBytes($directContent)
$putReq = [System.Net.HttpWebRequest]::Create($presignUp.Body.data.url)
$putReq.Method = "PUT"
$putReq.ContentType = "text/plain"
$putReq.ContentLength = $directBytes.Length
$ps = $putReq.GetRequestStream(); $ps.Write($directBytes, 0, $directBytes.Length); $ps.Close()
$putResp = $putReq.GetResponse()
$putStatus = [int]$putResp.StatusCode
$putResp.Close()
Assert-Condition ($putStatus -eq 200) "客戶端直接使用預簽名 URL HTTP PUT 上傳 S3 成功 (HTTP=$putStatus)"
$CreatedKeys.Add($presignUp.Body.data.objectKey)

$verifyDirect = Invoke-Api -Method "GET" -Path "/objects/metadata?objectKey=$([System.Uri]::EscapeDataString($presignUp.Body.data.objectKey))"
Assert-Condition ($verifyDirect.StatusCode -eq 200 -and $verifyDirect.Body.data.size -eq $directBytes.Length) "後端 HEAD 核驗直傳物件已落庫且大小相符"

# ==============================================================================
# Step 7: 預簽名限時下載 GET URL（含中文另存檔名 Content-Disposition）
# ==============================================================================
Write-Section "7. 預簽名限時下載 GET 實測 (POST /presign/download -> 直接 GET S3)"
$presignDl = Invoke-Api -Method "POST" -Path "/presign/download" -TraceId "trace-s3-pdl-$RunTag" -Body @{
    objectKey        = $presignUp.Body.data.objectKey
    expirySeconds    = 300
    downloadFilename = "2026對帳單.txt"
}
Assert-Condition ($presignDl.StatusCode -eq 200 -and $presignDl.Body.data.httpMethod -eq "GET") "取得限時下載預簽名網址成功"

$getReq = [System.Net.HttpWebRequest]::Create($presignDl.Body.data.url)
$getReq.Method = "GET"
$getResp = $getReq.GetResponse()
$dispHeader = $getResp.Headers["Content-Disposition"]
$getReader = New-Object System.IO.StreamReader($getResp.GetResponseStream(), [System.Text.Encoding]::UTF8)
$downloadedViaPresign = $getReader.ReadToEnd()
$getReader.Close(); $getResp.Close()
Assert-Condition ($downloadedViaPresign -eq $directContent -and $dispHeader -like "*attachment*") "直接透過預簽名 URL 下載內容一致且含 Content-Disposition: attachment"

# ==============================================================================
# Step 8: 單筆刪除 + 404 驗證 + 批次刪除 + 路徑穿越 400 防護驗證
# ==============================================================================
Write-Section "8. 單筆刪除 (404 驗證) + 批次刪除 + 路徑穿越 (400 防護)"
$delOne = Invoke-Api -Method "DELETE" -Path "/objects?objectKey=$encodedTextKey" -TraceId "trace-s3-del1-$RunTag"
Assert-Condition ($delOne.StatusCode -eq 200) "單筆刪除 $textKey 成功"

$afterDel = Invoke-Api -Method "GET" -Path "/objects/metadata?objectKey=$encodedTextKey" -TraceId "trace-s3-404-$RunTag"
Assert-Condition ($afterDel.StatusCode -eq 404 -and $afterDel.Body.code -eq 404) "刪除後重查中繼資料正確回傳 HTTP 404 / Code 404"

$remainingKeys = @($CreatedKeys | Where-Object { $_ -ne $textKey })
$batchDel = Invoke-Api -Method "POST" -Path "/objects/batch-delete" -TraceId "trace-s3-bdel-$RunTag" -Body @{
    objectKeys = $remainingKeys
}
Assert-Condition ($batchDel.StatusCode -eq 200 -and $batchDel.Body.data.deletedCount -eq $remainingKeys.Count) "批次刪除其餘測試檔成功 (Deleted=$($batchDel.Body.data.deletedCount)/$($remainingKeys.Count))"

$traversal = Invoke-Api -Method "GET" -Path "/objects/metadata?objectKey=$([System.Uri]::EscapeDataString('../etc/passwd'))" -TraceId "trace-s3-sec-$RunTag"
Assert-Condition ($traversal.StatusCode -eq 400 -and $traversal.Body.code -eq 400) "偵測到路徑穿越 (../etc/passwd) 正確攔截回傳 HTTP 400 / Code 400"

# ==============================================================================
# 總結報告
# ==============================================================================
Write-Section "測試總結"
Write-Host "  PASS : $PassCount" -ForegroundColor Green
Write-Host "  FAIL : $FailCount" -ForegroundColor $(if ($FailCount -eq 0) { "Green" } else { "Red" })

if ($FailCount -gt 0) {
    exit 1
}
exit 0
