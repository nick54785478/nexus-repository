---
name: sdk-module-harness
description: >-
  End-to-end architecture, implementation, verification harness, and release workflow
  for adding or refactoring standalone starter modules in blcpgt-infra-sdk and their
  matching CQRS verification slices in demo-service. Use this skill whenever the user
  asks to plan, create, expand, refactor, verify, or release a new blcpgt-infra-starter-*
  SDK module (e.g., s3blob, redis, amqp, excel, pdf) or add a demo-service sample slice.
---

# `blcpgt-infra-sdk` Submodule Expansion & Verification Harness

Follow this 7-phase runbook whenever expanding `blcpgt-infra-sdk` with a new starter slice (`<name>`, e.g. `s3blob`, `redis`, `amqp`, `excel`, `pdf`) or refactoring an existing one. Every phase ends with an explicit verification gate.

## Phase 0: Spec & Architecture Alignment (Plan Before Coding)

1. Confirm scope and module naming (`blcpgt-infra-starter-<name>`, package `com.blcpgt.sdk.<name>`, property prefix `blcpgt.<name>.*`).
2. Enforce strict dependency boundaries:
   - Allowed internal dependency: **only** `blcpgt-infra-core` (pure Java `BaseException` / `CommonErrorCode` / `BaseEvent`).
   - Forbidden: **zero** dependency on any other `blcpgt-infra-starter-*` module.
   - Forbidden in `application/port/` & `application/contract/`: zero vendor SDK, Spring Web/Servlet, JPA, or ORM types.
3. Land the design spec first at `doc/03-子模組設計/<name>/blcpgt-infra-starter-<name>-架構與規格設計手冊.md` and update [doc/BACKLOG.md](../../../doc/BACKLOG.md) using **relative links only** (never `file:///`).

## Phase 1: SDK Starter Implementation (`blcpgt-infra-sdk`)

1. Register the module in:
   - `blcpgt-infra-sdk/pom.xml` (`<modules>`, `<properties>` version, `<dependencyManagement>`)
   - `blcpgt-infra-sdk/blcpgt-infra-bom/pom.xml` (`<dependencyManagement>`)
   - `blcpgt-infra-sdk/blcpgt-infra-starter-<name>/pom.xml`
2. Implement the lean hexagonal structure (see [templates.md](./references/templates.md)):
   - `application/port/` (pure Java `...Operator` / `...Publisher` / `...Strategy` SPIs)
   - `application/contract/` (immutable Java `record`s or `AutoCloseable` stream wrappers)
   - `application/exception/` (subclasses of `core.BaseException` mapped to standard `CommonErrorCode` HTTP codes: `400`, `404`, `429`, `503`)
   - `infra/support/` (non-adapter helpers such as key prefix resolvers / sanitizers / default strategies)
   - `infra/adapter/` (outbound engine adapters, avoiding brittle Spring Data bridge methods — see [pitfalls-and-checklists.md](./references/pitfalls-and-checklists.md))
   - `config/` (`<Name>SdkProperties`, `<Name>SdkAutoConfiguration` with `@ConditionalOnMissingBean`, sub-feature toggles, and `destroyMethod = "close"` for pooled clients)
   - `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
3. Write Gherkin BDD Javadocs (`Feature / Scenario / Given-When-Then`) on every unit test, including an `ApplicationContextRunner` auto-configuration test.
4. Build, test, and install locally:
   ```powershell
   mvn -f blcpgt-infra-sdk\pom.xml clean test install -o
   ```
   Confirm `BUILD SUCCESS` across **all** reactor modules.

## Phase 2: Usage Manual & Documentation Hub Sync

1. Write `doc/03-子模組設計/<name>/blcpgt-infra-starter-<name>-配置與使用手冊.md` with BOM dependency, YAML switching matrix, Java 21 usage examples, exception HTTP status mapping, and troubleshooting FAQ.
2. Add bidirectional relative links between the Architecture Spec, Usage Manual, [doc/BACKLOG.md](../../../doc/BACKLOG.md), and root [README.md](../../../README.md).

## Phase 3: `demo-service` Hexagonal CQRS Verification Slice

1. Add `blcpgt-infra-starter-<name>` to `demo-service/pom.xml`.
2. Add a dedicated single-module profile `demo-service/src/main/resources/application-<name>.yml` (disabling unrelated Kafka/RabbitMQ listeners) and add a local Docker Compose file under `docker-compose/docker-compose-<middleware>.yml` if an external middleware is required.
3. Implement `com.infra.<name>` strictly per `.agents/AGENTS.md`:
   - `application/contract/`: `V+N+Command`, `V+N+Query`, `N+Gotten/Searched+Result`
   - `application/port/in/`: single-responsibility `...UseCase` interfaces
   - `application/port/out/`: `...GatewayPort` (and optional JPA repository port)
   - `application/service/`: separate `...CommandService` and `...QueryService`
   - `infrastructure/adapter/`: `...GatewayAdapter`
   - `presentation/resource/{in,out}/`: pure data carrier `V+N+Resource` / `N+Ved+Resource` (zero conversion methods)
   - `presentation/assembler/`: `...ResourceAssembler` (ACL)
   - `presentation/rest/`: `...Controller` injecting only `UseCase`s + `Assembler` (plus `GET /status`)
4. Update `ApplicationYamlConfigTest` and add Gherkin BDD unit tests for CommandService, QueryService, GatewayAdapter, and MockMvc Controller (with `GlobalExceptionHandler`).
5. Run `mvn -f demo-service\pom.xml test -o` and confirm `BUILD SUCCESS`.

## Phase 4: API Test Scenario Manual & Windows PowerShell 5.1 Scripts

1. Add `demo-service/doc/0N-<Name>子模組API測試情境手冊.md` with complete copy-pasteable JSON `Request Data`, business rationale ("情境說明與使用時機"), expected results, and execution commands.
2. Add `demo-service/scripts/test-<name>-sample-api.ps1` following the Windows PowerShell 5.1 rules in [pitfalls-and-checklists.md](./references/pitfalls-and-checklists.md):
   - Always save `.ps1` files as **UTF-8 with BOM (`EF BB BF`)**.
   - Always use `[System.Net.HttpWebRequest]` + `StreamReader(..., UTF8)` (never `Invoke-WebRequest` on Spring Boot JSON).
   - Always wrap filtered counts in `@(...).Count`.

## Phase 5: Run the Automated Verification Harness

Before finishing or releasing, run the executable harness script from the repository root:

```powershell
powershell -ExecutionPolicy Bypass -File .\.agents\skills\sdk-module-harness\scripts\verify-sdk-harness.ps1
```

Optional flags:
- `-FixBom`: automatically restores UTF-8 BOM (`EF BB BF`) on any `.ps1` script missing it before parsing.
- `-RunMaven`: also executes offline Maven tests for both `blcpgt-infra-sdk` and `demo-service`.
- `-Strict`: fails on warnings (such as `Invoke-WebRequest` usage in `.ps1` scripts).

The harness enforces:
1. Zero inter-starter Maven dependencies across `blcpgt-infra-starter-*`.
2. Zero framework/vendor SDK leakage inside `application/port/` and `application/contract/`.
3. UTF-8 BOM + zero PowerShell 5.1 `Parser::ParseFile` errors across all `demo-service/scripts/*.ps1`.
4. Zero `file:///` links and zero broken relative links across `README.md`, `doc/**/*.md`, and `demo-service/doc/**/*.md`.

## Phase 6: Release Workflow (Only When User Explicitly Requests)

See [pitfalls-and-checklists.md](./references/pitfalls-and-checklists.md) for the exact commands:
1. **GitHub Portfolio Push (`origin main`)**: Temporarily move `blcpgt-infra-sdk/.git` to `.agents/blcpgt-sdk-git-temp` inside `try/finally` during `git add -A` so `blcpgt-infra-sdk` stays a browsable `040000 tree` (zero `160000` gitlinks) while preserving local GitLab history.
2. **Local GitLab CI -> Nexus 3 (`maven-snapshots`)**: Commit and push `blcpgt-infra-sdk` on branch `dev`, then verify all 3 CI stages (`build-and-test`, `sonarqube-check`, `deploy-snapshot`) succeed.
