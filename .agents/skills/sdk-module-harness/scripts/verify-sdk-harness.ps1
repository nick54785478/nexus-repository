<#
.SYNOPSIS
    blcpgt-infra-sdk & demo-service Architecture and Quality Verification Harness
.DESCRIPTION
    Mechanically enforces 6 hard invariants across blcpgt-infra-sdk and demo-service:
      1. Zero inter-starter Maven coupling (blcpgt-infra-starter-* may only depend on blcpgt-infra-core)
      2. Port & Contract purity (zero AWS SDK / Redisson / Spring Web / Servlet / JPA leakage)
      3. Windows PowerShell 5.1 script safety (UTF-8 BOM, ParseErrors=0, no Invoke-WebRequest)
      4. Markdown relative link & GitHub portability audit (zero file:/// and zero broken links)
      5. Embedded SDK Git tree integrity (040000 tree in root HEAD + intact blcpgt-infra-sdk/.git)
      6. (Optional -RunMaven) Offline Maven unit tests for blcpgt-infra-sdk and demo-service
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\.agents\skills\sdk-module-harness\scripts\verify-sdk-harness.ps1 -Strict
    powershell -ExecutionPolicy Bypass -File .\.agents\skills\sdk-module-harness\scripts\verify-sdk-harness.ps1 -FixBom -RunMaven -Strict
#>
param(
    [switch]$RunMaven,
    [switch]$Strict,
    [switch]$FixBom,
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$MvnCmd = "mvn"
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$FailCount = 0
$WarnCount = 0
$PassCount = 0

function Pass([string]$Msg) {
    $script:PassCount++
    Write-Host "  [PASS] $Msg" -ForegroundColor Green
}

function Fail([string]$Msg) {
    $script:FailCount++
    Write-Host "  [FAIL] $Msg" -ForegroundColor Red
}

function Warn([string]$Msg) {
    $script:WarnCount++
    if ($Strict) {
        $script:FailCount++
        Write-Host "  [FAIL-STRICT] $Msg" -ForegroundColor Red
    } else {
        Write-Host "  [WARN] $Msg" -ForegroundColor Yellow
    }
}

Write-Host "==============================================================================" -ForegroundColor Cyan
Write-Host " blcpgt-infra-sdk Architecture & Quality Verification Harness" -ForegroundColor Cyan
Write-Host "==============================================================================" -ForegroundColor Cyan

# Gate 1: Zero Inter-Starter Coupling Audit
Write-Host "`n[Gate 1] Auditing zero inter-starter Maven coupling..." -ForegroundColor Cyan
$starterDirs = Get-ChildItem -Path "blcpgt-infra-sdk" -Directory -Filter "blcpgt-infra-starter-*"
$couplingViolations = @()
foreach ($dir in $starterDirs) {
    $pomPath = Join-Path $dir.FullName "pom.xml"
    if (-not (Test-Path $pomPath)) { continue }
    [xml]$pom = Get-Content $pomPath -Raw -Encoding UTF8
    $deps = @($pom.project.dependencies.dependency)
    foreach ($dep in $deps) {
        if ($dep.groupId -eq "com.blcpgt.sdk" -and $dep.artifactId -like "blcpgt-infra-starter-*") {
            $couplingViolations += "$($dir.Name) -> $($dep.artifactId)"
        }
    }
}
if ($couplingViolations.Count -eq 0) {
    Pass "Scanned $($starterDirs.Count) starter modules: zero inter-starter coupling"
} else {
    foreach ($v in $couplingViolations) { Fail "Forbidden inter-starter dependency: $v" }
}

# Gate 2: Port & Contract Purity Audit
Write-Host "`n[Gate 2] Auditing application/port and application/contract purity..." -ForegroundColor Cyan
$forbiddenImportRegex = '^\s*import\s+(software\.amazon\.awssdk\.|org\.redisson\.|org\.springframework\.web\.|org\.springframework\.data\.redis\.|jakarta\.servlet\.|jakarta\.persistence\.|org\.hibernate\.)'
$purityViolations = @()
foreach ($dir in $starterDirs) {
    $javaFiles = Get-ChildItem -Path $dir.FullName -Filter "*.java" -Recurse -File |
        Where-Object { $_.FullName -match "\\src\\main\\java\\.*\\application\\(port|contract)\\" }
    foreach ($jf in $javaFiles) {
        $matches = Select-String -Path $jf.FullName -Pattern $forbiddenImportRegex
        foreach ($m in $matches) {
            $purityViolations += "$($dir.Name)/$($jf.Name):L$($m.LineNumber) -> $($m.Line.Trim())"
        }
    }
}
if ($purityViolations.Count -eq 0) {
    Pass "All starter Ports & Contracts are free of vendor SDK / Web / ORM leakage"
} else {
    foreach ($v in $purityViolations) { Fail "Port/Contract leakage: $v" }
}

# Gate 3: PowerShell 5.1 Script Safety Audit
Write-Host "`n[Gate 3] Auditing PowerShell 5.1 UTF-8 BOM, syntax, and HTTP client safety..." -ForegroundColor Cyan
$psFiles = @(Get-ChildItem -Path "demo-service\scripts" -Filter "*.ps1" -ErrorAction SilentlyContinue)
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$utf8WithBom = New-Object System.Text.UTF8Encoding($true)
$psErrors = 0
foreach ($f in $psFiles) {
    $bytes = [System.IO.File]::ReadAllBytes($f.FullName)
    $hasBom = ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF)
    if (-not $hasBom -and $FixBom) {
        [System.IO.File]::WriteAllText($f.FullName, [System.IO.File]::ReadAllText($f.FullName, $utf8NoBom), $utf8WithBom)
        Write-Host "  [FIXED] Restored UTF-8 BOM: $($f.Name)" -ForegroundColor Yellow
        $hasBom = $true
    }
    if (-not $hasBom) {
        Fail "$($f.Name) is missing UTF-8 BOM (EF BB BF); pass -FixBom to restore"
        $psErrors++
    }
    $tokens = $null; $parseErrs = $null
    [System.Management.Automation.Language.Parser]::ParseFile($f.FullName, [ref]$tokens, [ref]$parseErrs) | Out-Null
    if ($parseErrs.Count -gt 0) {
        Fail "$($f.Name) failed PS 5.1 ParseFile ($($parseErrs.Count) errors)"
        $psErrors++
    }
    $rawText = [System.IO.File]::ReadAllText($f.FullName, [System.Text.Encoding]::UTF8)
    if ($rawText -match '\bInvoke-WebRequest\b') {
        Warn "$($f.Name) uses Invoke-WebRequest; prefer [System.Net.HttpWebRequest] + UTF8 StreamReader"
    }
}
if ($psErrors -eq 0) {
    Pass "Checked $($psFiles.Count) scripts: all have UTF-8 BOM and ParseErrors = 0"
}

# Gate 4: Markdown Relative Links & GitHub Portability Audit
Write-Host "`n[Gate 4] Auditing Markdown relative links and zero file:/// URIs..." -ForegroundColor Cyan
$mdFiles = @()
if (Test-Path "README.md") { $mdFiles += Get-Item "README.md" }
if (Test-Path "doc") { $mdFiles += Get-ChildItem -Path "doc" -Filter "*.md" -Recurse -File }
if (Test-Path "demo-service\doc") { $mdFiles += Get-ChildItem -Path "demo-service\doc" -Filter "*.md" -Recurse -File }

$mdFileUriCount = 0
$mdBrokenLinks = @()
foreach ($mf in $mdFiles) {
    $content = [System.IO.File]::ReadAllText($mf.FullName, [System.Text.Encoding]::UTF8)
    $fileUris = [regex]::Matches($content, "file:///")
    if ($fileUris.Count -gt 0) {
        $mdFileUriCount += $fileUris.Count
        Fail "$($mf.FullName) contains $($fileUris.Count) forbidden file:/// URI(s)"
    }
    $links = [regex]::Matches($content, "\]\((?!https?://|#|mailto:)([^)]+)\)")
    foreach ($lm in $links) {
        $rel = ($lm.Groups[1].Value -replace "#.*$", "").Trim()
        if ([string]::IsNullOrWhiteSpace($rel)) { continue }
        $target = Join-Path $mf.DirectoryName $rel
        if (-not (Test-Path $target)) {
            $mdBrokenLinks += "$($mf.Name) -> $rel"
        }
    }
}
if ($mdFileUriCount -eq 0 -and $mdBrokenLinks.Count -eq 0) {
    Pass "Scanned $($mdFiles.Count) Markdown docs: file:/// = 0 and broken links = 0"
} else {
    foreach ($bl in $mdBrokenLinks) { Fail "Broken relative link: $bl" }
}

# Gate 5: Root vs Embedded SDK Git Tree Integrity Audit
Write-Host "`n[Gate 5] Auditing root vs embedded blcpgt-infra-sdk Git tree integrity..." -ForegroundColor Cyan
$treeLine = (git ls-tree HEAD blcpgt-infra-sdk 2>$null)
if ($treeLine -match '^040000\s+tree\s+') {
    Pass "Root HEAD tracks blcpgt-infra-sdk as 040000 tree (no broken 160000 gitlink)"
} else {
    Fail "Root HEAD does not track blcpgt-infra-sdk as 040000 tree (actual: $treeLine)"
}
if (Test-Path "blcpgt-infra-sdk\.git") {
    Pass "Local blcpgt-infra-sdk/.git repository is intact"
} else {
    Warn "Local blcpgt-infra-sdk/.git not found"
}

# Gate 6 (Optional): Offline Maven Unit Tests
if ($RunMaven) {
    Write-Host "`n[Gate 6] Running offline Maven tests (blcpgt-infra-sdk + demo-service)..." -ForegroundColor Cyan
    if (-not [string]::IsNullOrWhiteSpace($JavaHome)) {
        $env:JAVA_HOME = $JavaHome
    }
    $resolvedMvn = $MvnCmd
    if (-not (Get-Command $resolvedMvn -ErrorAction SilentlyContinue)) {
        $ideaMvn = Join-Path $env:LOCALAPPDATA "Programs\IntelliJ IDEA Community Edition\plugins\maven\lib\maven3\bin\mvn.cmd"
        if (Test-Path $ideaMvn) { $resolvedMvn = $ideaMvn }
    }
    & $resolvedMvn -f blcpgt-infra-sdk\pom.xml test -o
    if ($LASTEXITCODE -eq 0) {
        Pass "blcpgt-infra-sdk reactor tests BUILD SUCCESS"
    } else {
        Fail "blcpgt-infra-sdk reactor tests failed (ExitCode=$LASTEXITCODE)"
    }

    & $resolvedMvn -f demo-service\pom.xml test -o
    if ($LASTEXITCODE -eq 0) {
        Pass "demo-service tests BUILD SUCCESS"
    } else {
        Fail "demo-service tests failed (ExitCode=$LASTEXITCODE)"
    }
}

Write-Host "`n==============================================================================" -ForegroundColor Cyan
Write-Host " Harness Summary: PASS=$PassCount | WARN=$WarnCount | FAIL=$FailCount" -ForegroundColor $(if ($FailCount -eq 0) { "Green" } else { "Red" })
Write-Host "==============================================================================" -ForegroundColor Cyan

if ($FailCount -gt 0) { exit 1 }
exit 0
