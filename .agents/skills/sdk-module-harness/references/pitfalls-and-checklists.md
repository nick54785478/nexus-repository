# Battle-Tested Pitfalls & Operational Checklists

Lessons learned directly from building, live-testing, and releasing `blcpgt-infra-sdk` on Windows + Spring Boot 4.2.0 + JDK 21/22.

---

## 1. Spring Boot 4.2 + Third-Party Bridge Traps

### Redisson 4.3.1 vs Spring Data Redis 4.2.0 (`AbstractMethodError`)
- **Symptom**: `RedissonClient` native APIs (`RLock`, `RRateLimiter`) succeed, while `StringRedisTemplate.opsForValue().set(..., Duration)` / `setIfAbsent(..., Duration)` throws `AbstractMethodError` (HTTP 500).
- **Root Cause**: Spring Data Redis 4.2.0 added `abstract Boolean set(byte[], byte[], SetCondition, Expiration)` on `RedisStringCommands`, which `redisson-spring-data-40:4.3.1` does not implement.
- **Fix Rule**: In `blcpgt-infra-starter-redis`, bypass `StringRedisTemplate` and use `RedissonClient.getBucket(key, StringCodec.INSTANCE)` + `RKeys` + `RAtomicLong` directly. This stores 100% clean UTF-8 strings/JSON with zero Spring Data bridge risk.

### AWS SDK for Java v2 (>= 2.30) Flexible Checksum Trap
- **Symptom**: `PutObject` / `UploadPart` returns `400 Bad Request` or `501 Not Implemented` on Cloudflare R2, older MinIO, RustFS, Ceph RGW, or Aliyun OSS (S3 compat).
- **Root Cause**: AWS SDK v2.30+ defaults to `RequestChecksumCalculation.WHEN_SUPPORTED` (`x-amz-checksum-crc32` + chunked trailer).
- **Fix Rule**: Default `checksum-when-required: true` (`WHEN_REQUIRED`) and `chunked-encoding-enabled: false` in `S3BlobSdkAutoConfiguration`.

### Internal vs External Endpoint for S3 Presigned URLs
- **Symptom**: Presigned URL works inside Docker but returns `403 SignatureDoesNotMatch` from a host browser.
- **Root Cause**: AWS SigV4 signs the `Host` header; string-replacing the URL host after signing invalidates the signature.
- **Fix Rule**: Configure a dedicated `S3Presigner` bean bound to `public-endpoint` (falling back to `endpoint` when blank), and include `Content-Type` in `PresignedBlobUrl.requiredHeaders` for `PUT` uploads.

### `GlobalExceptionHandler` Dynamic HTTP Status Mapping
- **Rule**: Never hardcode `@ResponseStatus(HttpStatus.BAD_REQUEST)` on `handleBaseException(BaseException)`. Return `ResponseEntity<ApiResponse<Void>>` resolving `HttpStatus.resolve(ex.getCode())` when `isError()` (`400`, `401`, `403`, `404`, `409`, `429`, `503`), falling back to `400` for custom 5-digit business error codes.

---

## 2. YAML & Windows PowerShell 5.1 Pitfalls

1. **Numeric-like YAML passwords with leading zeros (e.g. `0935`)**:
   - Always quote them in YAML: `password: "${REDIS_PASSWORD:0935}"`, otherwise YAML parses octal/integer values.
2. **PowerShell 5.1 UTF-8 BOM Requirement**:
   - PS 5.1 interprets `.ps1` files without `EF BB BF` as system ANSI (Big5/CP950 on Traditional Chinese Windows), causing garbled strings and `TerminatorExpectedAtEndOfString` parse errors.
   - Always save `.ps1` files with `New-Object System.Text.UTF8Encoding($true)` and verify via `[System.Management.Automation.Language.Parser]::ParseFile(...)`.
3. **PowerShell 5.1 `Invoke-WebRequest` UTF-8 & Error Stream Bugs**:
   - Spring Boot 3/4 returns `Content-Type: application/json` without `; charset=utf-8`, which PS 5.1 decodes as ISO-8859-1 (mojibake).
   - On HTTP 4xx/429, `Invoke-WebRequest` drains `GetResponseStream()` before throwing `WebException`, leaving error bodies blank.
   - Always use `[System.Net.HttpWebRequest]` + `StreamReader(..., [System.Text.Encoding]::UTF8)`.
4. **PowerShell 5.1 Scalar Unwrapping on `.Count`**:
   - When `Where-Object` matches exactly 1 object, `(...).Count` returns `$null` (blank output) and `$single + $array` throws `op_Addition`. Always wrap in `@(...)`.

---

## 3. Dual-Remote Git Release Checklist (GitHub Portfolio + Local GitLab CI -> Nexus)

### Local Build Environment (Windows)
- `JAVA_HOME`: JDK 21+ (e.g. `%USERPROFILE%\.jdks\temurin-22.0.2` or system `JAVA_HOME`)
- Maven: `mvn` on `PATH` (or IntelliJ bundled `%LOCALAPPDATA%\Programs\IntelliJ IDEA Community Edition\plugins\maven\lib\maven3\bin\mvn.cmd`)
- Offline build when dependencies are cached: add `-o`.

### Pushing Root Portfolio Repo to GitHub (`origin main`) Safely
`blcpgt-infra-sdk/` contains its own `.git` pointing to local GitLab (`http://localhost:8888/infra-group/core-module.git`). Running `git add -A` in root while `blcpgt-infra-sdk/.git` is present creates a broken `160000` gitlink on GitHub. Always use:

```powershell
$sdkGit = "blcpgt-infra-sdk\.git"
$tempGit = ".agents\blcpgt-sdk-git-temp"
try {
    if (Test-Path $sdkGit) { Move-Item $sdkGit $tempGit -Force }
    git add -A
} finally {
    if (Test-Path $tempGit) { Move-Item $tempGit $sdkGit -Force }
}
git commit -m "<conventional commit message>"
git push origin main
git ls-tree HEAD blcpgt-infra-sdk   # MUST show: 040000 tree ...
Test-Path "blcpgt-infra-sdk\.git"   # MUST be: True
```

### Triggering Local GitLab CI -> Nexus 3 (`maven-snapshots`)
1. Verify containers are healthy: `infra-gitlab`, `infra-gitlab-runner`, `infra-sonarqube`, `infra-sonarqube-db`, `infra-nexus`.
2. Commit and push inside `blcpgt-infra-sdk`:
   ```powershell
   git -C blcpgt-infra-sdk add -A
   git -C blcpgt-infra-sdk commit -m "<message>"
   git -C blcpgt-infra-sdk push origin dev
   ```
3. Inspect latest pipeline status (GitLab 17+ partitioned tables):
   ```powershell
   docker exec infra-gitlab gitlab-psql -d gitlabhq_production -c "SELECT p.id, p.ref, left(encode(p.sha,'hex'),7) AS sha, p.status, b.name, b.status AS job_status FROM p_ci_pipelines p JOIN p_ci_builds b ON b.commit_id = p.id WHERE p.id = (SELECT max(id) FROM p_ci_pipelines) ORDER BY b.id;"
   ```
   Wait until all 3 jobs (`build-and-test`, `sonarqube-check`, `deploy-snapshot`) report `success`.
